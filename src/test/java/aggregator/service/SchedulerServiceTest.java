package aggregator.service;

import aggregator.exception.InvalidPollingParamsException;
import aggregator.exception.PollingAlreadyRunningException;
import aggregator.model.AggregatedRecord;
import aggregator.model.QueryParams;
import aggregator.storage.RecordStorage;
import aggregator.storage.WriteMode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SchedulerServiceTest {
    @Mock
    private DataAggregator aggregator_;

    @Mock
    private ObjectProvider<ScheduledThreadPoolExecutor> pools_;

    @Mock
    private RecordStorage storage_;

    private SchedulerService scheduler_;
    private QueryParams params_;

    @BeforeEach
    void setUp() {
        scheduler_ = new SchedulerService(aggregator_, pools_);

        params_ = new QueryParams();
        params_.add("country", "ru");
    }

    @AfterEach
    void tearDown() {
        scheduler_.stop();
    }

    @Test
    void testStartAndStop() throws IOException {
        when(pools_.getObject()).thenAnswer(invocation -> new ScheduledThreadPoolExecutor(1));

        startScheduler();

        assertTrue(scheduler_.isRunning());

        scheduler_.stop();

        assertFalse(scheduler_.isRunning());
    }

    @Test
    void testStopWithoutStart() {
        assertFalse(scheduler_.isRunning());

        assertDoesNotThrow(() -> scheduler_.stop());

        verifyNoInteractions(pools_);
    }

    @Test
    void testDoubleStart() throws IOException {
        when(pools_.getObject()).thenAnswer(invocation -> new ScheduledThreadPoolExecutor(1));

        startScheduler();

        assertThrows(PollingAlreadyRunningException.class, () -> startScheduler());

        assertTrue(scheduler_.isRunning());

        verify(pools_, times(1)).getObject();
    }

    @Test
    void testRestart() throws IOException {
        when(pools_.getObject()).thenAnswer(invocation -> new ScheduledThreadPoolExecutor(1));

        startScheduler();

        assertTrue(scheduler_.isRunning());

        scheduler_.stop();

        assertFalse(scheduler_.isRunning());

        startScheduler();

        assertTrue(scheduler_.isRunning());

        verify(pools_, times(2)).getObject();
    }

    @Test
    void testStatus() throws IOException {
        when(pools_.getObject()).thenAnswer(invocation -> new ScheduledThreadPoolExecutor(1));

        startScheduler();

        Map< String, Object > status = scheduler_.status();

        assertEquals(true, status.get("running"));
        assertEquals(List.of("openvan"), status.get("apis"));
        assertEquals(2, status.get("n"));
        assertEquals(10, status.get("t"));

        scheduler_.stop();

        Map< String, Object > stoppedStatus = scheduler_.status();

        assertEquals(false, stoppedStatus.get("running"));
        assertEquals(List.of(), stoppedStatus.get("apis"));
    }

    @ParameterizedTest
    @CsvSource({
            "0, 10",
            "-1, 10",
            "2, -1",
            "-1, -1"
    })
    void testInvalidPollingParams(int n, int t) {
        assertThrows(InvalidPollingParamsException.class,
                () -> scheduler_.start(
                        List.of("openvan"),
                        Map.of("openvan", List.of(params_)),
                        storage_,
                        Path.of("test.json"),
                        WriteMode.CREATE,
                        "json",
                        n,
                        t
                ));

        assertFalse(scheduler_.isRunning());

        verifyNoInteractions(pools_, aggregator_, storage_);
    }

    @Test
    void testEmptyApis() {
        assertThrows(InvalidPollingParamsException.class,
                () -> scheduler_.start(
                        List.of(),
                        Map.of(),
                        storage_,
                        Path.of("test.json"),
                        WriteMode.CREATE,
                        "json",
                        2,
                        10
                ));

        assertFalse(scheduler_.isRunning());

        verifyNoInteractions(pools_, aggregator_, storage_);
    }

    @Test
    void testMissingSourceParams() {
        assertThrows(InvalidPollingParamsException.class,
                () -> scheduler_.start(
                        List.of("openvan"),
                        Map.of(),
                        storage_,
                        Path.of("test.json"),
                        WriteMode.CREATE,
                        "json",
                        2,
                        10
                ));

        assertFalse(scheduler_.isRunning());

        verifyNoInteractions(pools_, aggregator_, storage_);
    }

    @Test
    void testEmptySourceParams() {
        assertThrows(InvalidPollingParamsException.class,
                () -> scheduler_.start(
                        List.of("openvan"),
                        Map.of("openvan", List.of()),
                        storage_,
                        Path.of("test.json"),
                        WriteMode.CREATE,
                        "json",
                        2,
                        10
                ));

        assertFalse(scheduler_.isRunning());

        verifyNoInteractions(pools_, aggregator_, storage_);
    }

    @Test
    void testDuplicateParams() throws Exception {
        ScheduledThreadPoolExecutor pool = new ScheduledThreadPoolExecutor(1);

        when(pools_.getObject()).thenReturn(pool);

        QueryParams duplicate = new QueryParams();
        duplicate.add("country", "ru");

        scheduler_.start(
                List.of("openvan"),
                Map.of("openvan", List.of(params_, duplicate)),
                storage_,
                Path.of("test.json"),
                WriteMode.APPEND,
                "json",
                1,
                60
        );

        pool.submit(() -> {}).get(5, TimeUnit.SECONDS);

        verify(aggregator_, times(1)).collect(eq("openvan"), any(QueryParams.class));
    }

    @Test
    void testZeroDelayWithDuplicateParams() throws Exception {
        when(pools_.getObject())
                .thenAnswer(invocation -> new ScheduledThreadPoolExecutor(1));

        QueryParams duplicate = new QueryParams();
        duplicate.add("country", "ru");

        CountDownLatch started = new CountDownLatch(2);
        CountDownLatch release = new CountDownLatch(1);

        when(aggregator_.collect(eq("openvan"), any(QueryParams.class)))
                .thenAnswer(invocation -> {
                    started.countDown();
                    release.await();

                    return List.of();
                });

        try {
            scheduler_.start(
                    List.of("openvan"),
                    Map.of("openvan", List.of(params_, duplicate)),
                    storage_,
                    Path.of("test.json"),
                    WriteMode.APPEND,
                    "json",
                    2,
                    0
            );

            assertTrue(started.await(5, TimeUnit.SECONDS), "Две одинаковые задачи не запустились одновременно");

        } finally {
            release.countDown();
            scheduler_.stop();
        }
    }

    @Test
    void testConcurrencyLimit() throws Exception {
        when(pools_.getObject()).thenAnswer(invocation -> new ScheduledThreadPoolExecutor(1));

        AtomicInteger active = new AtomicInteger(0);
        AtomicInteger peak = new AtomicInteger(0);

        CountDownLatch firstTwo = new CountDownLatch(2);
        CountDownLatch release = new CountDownLatch(1);
        CountDownLatch completed = new CountDownLatch(3);

        when(aggregator_.collect(eq("openvan"), any(QueryParams.class))).thenAnswer(invocation -> {
                    int current = active.incrementAndGet();

                    peak.accumulateAndGet(current, Math::max);

                    try {
                        firstTwo.countDown();
                        release.await();

                        return List.of();
                    } finally {
                        active.decrementAndGet();
                        completed.countDown();
                    }
                });

        QueryParams second = new QueryParams();
        second.add("country", "de");

        QueryParams third = new QueryParams();
        third.add("country", "fr");

        try {
            scheduler_.start(
                    List.of("openvan"),
                    Map.of("openvan", List.of(params_, second, third)),
                    storage_,
                    Path.of("test.json"),
                    WriteMode.APPEND,
                    "json",
                    2,
                    60
            );

            assertTrue(firstTwo.await(5, TimeUnit.SECONDS));

            assertEquals(2, active.get());

            release.countDown();

            assertTrue(completed.await(5, TimeUnit.SECONDS));

            assertEquals(2, peak.get());

            verify(aggregator_, times(3))
                    .collect(eq("openvan"), any(QueryParams.class));

        } finally {
            release.countDown();
            scheduler_.stop();
        }
    }

    @Test
    void testFixedDelay() throws Exception {
        when(pools_.getObject()).thenAnswer(invocation -> new ScheduledThreadPoolExecutor(1));

        AtomicInteger calls = new AtomicInteger(0);

        AtomicLong firstEnd = new AtomicLong();
        AtomicLong secondStart = new AtomicLong();

        CountDownLatch saving = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        CountDownLatch repeated = new CountDownLatch(1);

        AggregatedRecord record = new AggregatedRecord(
                "openvan",
                "fuel",
                "gasoline",
                Instant.now(),
                Map.of("country", "RU", "price", "75.5")
        );

        when(aggregator_.collect(eq("openvan"), any(QueryParams.class)))
                .thenAnswer(invocation -> {
                    int number = calls.incrementAndGet();

                    if (number == 2) {
                        secondStart.set(System.nanoTime());
                        repeated.countDown();
                    }

                    return List.of(record);
                });

        doAnswer(invocation -> {
            if (calls.get() == 1) {
                saving.countDown();
                release.await();

                firstEnd.set(System.nanoTime());
            }

            return null;
        }).when(storage_).save(any(Path.class), anyList(), eq(true));

        try {
            scheduler_.start(
                    List.of("openvan"),
                    Map.of("openvan", List.of(params_)),
                    storage_,
                    Path.of("test.json"),
                    WriteMode.APPEND,
                    "json",
                    2,
                    1
            );

            assertTrue(saving.await(5, TimeUnit.SECONDS));

            assertFalse(repeated.await(300, TimeUnit.MILLISECONDS));

            release.countDown();

            assertTrue(repeated.await(5, TimeUnit.SECONDS));

            long gap = secondStart.get() - firstEnd.get();

            assertTrue(gap >= TimeUnit.SECONDS.toNanos(1), "Интервал между опросами меньше одной секунды");

        } finally {
            release.countDown();
            scheduler_.stop();
        }
    }

    @Test
    void testContinueAfterHttpError() throws Exception {
        when(pools_.getObject()).thenAnswer(invocation -> new ScheduledThreadPoolExecutor(1));

        CountDownLatch repeated = new CountDownLatch(1);

        when(aggregator_.collect(eq("openvan"), any(QueryParams.class)))
                .thenThrow(new IOException("Ошибка HTTP"))
                .thenAnswer(invocation -> {
                    repeated.countDown();
                    return List.of();
                });

        scheduler_.start(
                List.of("openvan"),
                Map.of("openvan", List.of(params_)),
                storage_,
                Path.of("test.json"),
                WriteMode.APPEND,
                "json",
                1,
                1
        );

        assertTrue(repeated.await(5, TimeUnit.SECONDS));
    }

    @Test
    void testInterruptedPolling() throws Exception {
        ScheduledThreadPoolExecutor pool = new ScheduledThreadPoolExecutor(1);

        when(pools_.getObject()).thenReturn(pool);

        when(aggregator_.collect(eq("openvan"), any(QueryParams.class))).thenThrow(new InterruptedException("Опрос прерван"));

        scheduler_.start(
                List.of("openvan"),
                Map.of("openvan", List.of(params_)),
                storage_,
                Path.of("test.json"),
                WriteMode.APPEND,
                "json",
                1,
                10
        );

        pool.submit(() -> {}).get(5, TimeUnit.SECONDS);

        verify(aggregator_, times(1))
                .collect(eq("openvan"), any(QueryParams.class));

        verifyNoInteractions(storage_);

        assertTrue(pool.getQueue().isEmpty());
    }

    @Test
    void testCreateMode() throws Exception {
        when(pools_.getObject()).thenAnswer(invocation -> new ScheduledThreadPoolExecutor(1));

        scheduler_.start(
                List.of("openvan"),
                Map.of("openvan", List.of(params_)),
                storage_,
                Path.of("test.json"),
                WriteMode.CREATE,
                "json",
                2,
                10
        );

        verify(storage_, times(1)).save(Path.of("test.json"), List.of(), false);
    }

    @Test
    void testCleanUp() throws IOException {
        when(pools_.getObject()).thenAnswer(invocation -> new ScheduledThreadPoolExecutor(1));

        startScheduler();

        scheduler_.cleanUp();

        assertFalse(scheduler_.isRunning());
    }

    private void startScheduler() throws IOException {
        scheduler_.start(
                List.of("openvan"),
                Map.of("openvan", List.of(params_)),
                storage_,
                Path.of("test.json"),
                WriteMode.APPEND,
                "json",
                2,
                10
        );
    }
}