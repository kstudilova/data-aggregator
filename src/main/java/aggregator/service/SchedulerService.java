package aggregator.service;

import aggregator.exception.InvalidPollingParamsException;
import aggregator.exception.PollingAlreadyRunningException;
import aggregator.exception.PollingInterruptedException;
import aggregator.exception.PollingStopException;
import aggregator.model.AggregatedRecord;
import aggregator.model.QueryParams;
import aggregator.storage.RecordStorage;
import aggregator.storage.StorageSettings;
import aggregator.storage.WriteMode;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.net.http.HttpTimeoutException;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

@Service
public class SchedulerService {
    private static final Logger logger = LoggerFactory.getLogger(SchedulerService.class);

    private final DataAggregator aggregator_;
    private final ObjectProvider<ScheduledThreadPoolExecutor> pools_;

    private ScheduledThreadPoolExecutor scheduledExecutor_;

    private List< String > activeApis_ = List.of();
    private int concurrency_;
    private int delay_;

    private StorageSettings lastSettings_;

    public SchedulerService(DataAggregator aggregator, ObjectProvider<ScheduledThreadPoolExecutor> pools) {
        aggregator_ = aggregator;
        pools_ = pools;
    }

    public synchronized void start(
            List<String> apis,
            Map<String, List<QueryParams>> params,
            RecordStorage storage,
            Path path,
            WriteMode mode,
            String format,
            int n,
            int t) throws IOException {

        if (isRunning()) {
            throw new PollingAlreadyRunningException("Опрос API уже запущен");
        }

        if (n <= 0) {
            throw new InvalidPollingParamsException("Количество потоков должно быть больше нуля");
        }

        if (t < 0) {
            throw new InvalidPollingParamsException("Интервал не может быть отрицательным");
        }

        if (apis == null || apis.isEmpty()) {
            throw new InvalidPollingParamsException("Список источников не должен быть пустым");
        }

        if (params == null) {
            throw new InvalidPollingParamsException("Не указаны параметры источников");
        }

        for (String api : apis) {
            List<QueryParams> queries = params.get(api);

            if (queries == null || queries.isEmpty()) {
                throw new InvalidPollingParamsException("Не указаны параметры для источника: " + api);
            }
        }

        if (mode == WriteMode.CREATE) {
            storage.save(path, List.of(), false);
        }

        scheduledExecutor_ = pools_.getObject();

        try {
            scheduledExecutor_.setCorePoolSize(n);

            List< String > selectedApis = apis.stream().distinct().toList();

            for (String api : selectedApis) {
                Set< Map< String, String > > seen = new HashSet< >();

                for (QueryParams query : params.get(api)) {
                    if (t == 0) {
                        repeatImmediately(scheduledExecutor_, () -> executePollingTask(api, query, storage, path));
                    } else if (seen.add(Map.copyOf(query.getParams()))) {
                        scheduledExecutor_.scheduleWithFixedDelay(() -> executePollingTask(api, query, storage, path), 0, t, TimeUnit.SECONDS);
                    }
                }
            }

            activeApis_ = selectedApis;
            concurrency_ = n;
            delay_ = t;

            lastSettings_ = new StorageSettings(storage, path, format);
        } catch (RuntimeException e) {
            scheduledExecutor_.shutdownNow();

            logger.error("Ошибка запуска планировщика", e);

            throw e;
        }

        logger.info("Планировщик запущен. Потоков: {}, интервал: {} сек.", n, t);
    }

    public synchronized void stop() {
        if (!isRunning()) {
            return;
        }

        logger.info("Остановка планировщика");

        scheduledExecutor_.shutdown();

        try {
            if (!scheduledExecutor_.awaitTermination(30, TimeUnit.SECONDS)) {
                throw new PollingStopException("Планировщик не завершил работу за 30 секунд");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();

            throw new PollingStopException("Ожидание остановки планировщика прервано", e);
        }

        logger.info("Планировщик остановлен");
    }

    public synchronized boolean isRunning() {
        return scheduledExecutor_ != null && !scheduledExecutor_.isTerminated();
    }

    public synchronized Map< String, Object > status() {
        boolean running = isRunning();

        return Map.of(
                "running", running,
                "apis", running ? activeApis_ : List.of(),
                "n", concurrency_,
                "t", delay_
        );
    }

    public synchronized StorageSettings getLastSettings() {
        return lastSettings_;
    }

    @PreDestroy
    public void cleanUp() {
        stop();
    }

    private void repeatImmediately(ScheduledThreadPoolExecutor pool, Runnable poll) {
        pool.execute(new Runnable() {
            @Override
            public void run() {
                if (pool.isShutdown() || Thread.currentThread().isInterrupted()) {
                    return;
                }

                poll.run();

                try {
                    if (!pool.isShutdown() && !Thread.currentThread().isInterrupted()) {
                        pool.execute(this);
                    }
                } catch (RejectedExecutionException e) {
                    if (!pool.isShutdown()) {
                        throw e;
                    }
                }
            }
        });
    }

    private void executePollingTask(String apiName, QueryParams query, RecordStorage storage, Path path) {
        if (Thread.currentThread().isInterrupted()) {
            throw new PollingInterruptedException("Поток прерван");
        }

        logger.info("[START] {} {}", apiName, query.getParams());

        try {
            List< AggregatedRecord > records = aggregator_.collect(apiName, query);

            if (Thread.currentThread().isInterrupted()) {
                throw new PollingInterruptedException("Поток прерван");
            }

            if (records.isEmpty()) {
                logger.info("[END] {} {} EMPTY", apiName, query.getParams());
                return;
            }

            storage.save(path, records, true);

            logger.info("[END] {} {} OK records={}", apiName, query.getParams(), records.size());

        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();

            logger.error("[END] {} {} INTERRUPTED", apiName, query.getParams(), e);

            throw new PollingInterruptedException("Опрос прерван", e);

        } catch (PollingInterruptedException e) {
            logger.error("[END] {} {} INTERRUPTED", apiName, query.getParams(), e);

            throw e;

        } catch (HttpTimeoutException e) {
            logger.error("[END] {} {} TIMEOUT", apiName, query.getParams(), e);

        } catch (IOException e) {
            logger.error("[END] {} {} ERROR (IO)", apiName, query.getParams(), e);

        } catch (RuntimeException e) {
            logger.error("[END] {} {} ERROR ({})", apiName, query.getParams(), e.getClass().getSimpleName(), e);
        }
    }
}