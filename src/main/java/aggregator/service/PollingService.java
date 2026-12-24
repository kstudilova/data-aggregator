package aggregator.service;

import aggregator.config.AppProperties;
import aggregator.exception.InvalidPollingParamsException;
import aggregator.model.AggregatedRecord;
import aggregator.model.QueryParams;
import aggregator.model.StartRequest;
import aggregator.source.DataSource;
import aggregator.source.SourceRegistry;
import aggregator.storage.RecordStorage;
import aggregator.storage.StorageRegistry;
import aggregator.storage.StorageSettings;
import aggregator.storage.WriteMode;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.InvalidPathException;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
public class PollingService {
    private final SchedulerService scheduler_;
    private final SourceRegistry sourceRegistry_;
    private final StorageRegistry storageRegistry_;
    private final AppProperties properties_;
    private final Map<String, List<QueryParams>> defaultParams_;

    public PollingService(
            SchedulerService scheduler,
            SourceRegistry sourceRegistry,
            StorageRegistry storageRegistry,
            AppProperties properties,
            @Qualifier("defaultParams")
            Map< String, List<QueryParams > > defaultParams) {

        scheduler_ = scheduler;
        sourceRegistry_ = sourceRegistry;
        storageRegistry_ = storageRegistry;
        properties_ = properties;
        defaultParams_ = defaultParams;
    }

    public String start(StartRequest request) throws IOException {
        if (request == null) {
            request = new StartRequest();
        }

        int n = request.getN() != null ? request.getN() : properties_.getDefaultN();

        int t = request.getT() != null ? request.getT() : properties_.getDefaultT();

        String file = request.getFile() != null ? request.getFile() : properties_.getDefaultFilePath();

        String format = request.getFormat() != null ? request.getFormat() : properties_.getDefaultFormat();

        String modeStr = request.getMode() != null ? request.getMode() : properties_.getDefaultMode();

        List< String > apis = request.getApis() != null ? request.getApis() : properties_.getDefaultApis();

        WriteMode mode;

        try {
            mode = WriteMode.valueOf(modeStr.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new InvalidPollingParamsException("Режим записи должен быть create или append");
        }

        if (format == null || format.isBlank()) {
            throw new InvalidPollingParamsException("Не указан формат хранения");
        }

        format = format.toLowerCase(Locale.ROOT);

        RecordStorage storage = storageRegistry_.select(format);

        if (file == null || file.isBlank()) {
            throw new InvalidPollingParamsException("Не указан путь к файлу");
        }

        Path path;

        try {
            path = Path.of(file);
        } catch (InvalidPathException e) {
            throw new InvalidPollingParamsException("Некорректный путь к файлу: " + file);
        }

        Map< String, List< QueryParams > > params = new HashMap<>(defaultParams_);

        if (request.getSources() != null) {
            params.putAll(convertToQueryParams(request.getSources()));
        }

        if (apis == null || apis.isEmpty()) {
            throw new InvalidPollingParamsException(
                    "Список источников не должен быть пустым"
            );
        }

        for (String api : apis) {
            if (api == null || api.isBlank()) {
                throw new InvalidPollingParamsException(
                        "Название источника не должно быть пустым"
                );
            }

            DataSource source = sourceRegistry_.select(api);

            List<QueryParams> queries = params.get(api);

            if (queries == null || queries.isEmpty()) {
                throw new InvalidPollingParamsException(
                        "Не указаны параметры для источника: " + api
                );
            }

            for (QueryParams query : queries) {
                source.validate(query);
            }
        }

        scheduler_.start(apis, params, storage, path, mode, format, n, t);

        return "Опрос успешно запущен. Потоков: " + n + ", интервал: " + t + " сек.";
    }

    public List< AggregatedRecord > read(String source) throws IOException {
        StorageSettings settings = scheduler_.getLastSettings();

        if (settings == null) {
            String format = properties_.getDefaultFormat();

            RecordStorage storage = storageRegistry_.select(format);
            Path path = Path.of(properties_.getDefaultFilePath());

            settings = new StorageSettings(storage, path, format);
        }

        List< AggregatedRecord > records;

        try {
            records = settings.storage().read(settings.path());
        } catch (NoSuchFileException e) {
            return List.of();
        }

        if (source == null) {
            return records;
        }

        return records.stream().filter(record -> source.equals(record.getSource())).toList();
    }

    private Map< String, List< QueryParams > > convertToQueryParams(Map< String, List< Map< String, String > > > sources) {

        Map< String, List< QueryParams > > result = new HashMap< >();

        for (Map.Entry< String, List< Map< String, String > > > entry : sources.entrySet()) {
            String api = entry.getKey();

            if (api == null || api.isBlank()) {
                throw new InvalidPollingParamsException("Название источника не должно быть пустым");
            }

            sourceRegistry_.select(api);

            List< Map< String, String > > parameters = entry.getValue();

            if (parameters == null || parameters.isEmpty()) {
                throw new InvalidPollingParamsException("Пустой список запросов для: " + api);
            }

            List< QueryParams > queries = new ArrayList< >();

            for (Map< String, String > map : parameters) {
                if (map == null || map.isEmpty()) {
                    throw new InvalidPollingParamsException("Пустой набор параметров для: " + api);
                }

                QueryParams query = new QueryParams();

                map.forEach(query::add);

                queries.add(query);
            }

            result.put(api, queries);
        }
        return result;
    }
}