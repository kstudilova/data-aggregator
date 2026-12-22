package aggregator.storage;

import aggregator.model.AggregatedRecord;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class StorageConcurrencyTest {
    @TempDir
    Path tempDir_;

    @ParameterizedTest
    @ValueSource(strings = {"csv", "json"})
    void testConcurrentSave(String format) throws Exception {
        Gson gson = new GsonBuilder().setPrettyPrinting().create();

        RecordStorage storage = format.equals("csv") ? new CsvStorage(gson) : new JsonStorage(gson);

        Path path = tempDir_.resolve("test." + format);

        int threadCount = 5;

        CountDownLatch ready = new CountDownLatch(threadCount);
        CountDownLatch start = new CountDownLatch(1);

        List<Future<Void>> futures = new ArrayList<>();
        Set<String> expectedTitles = new HashSet<>();

        try (ExecutorService executor = Executors.newFixedThreadPool(threadCount)) {

            for (int i = 0; i < threadCount; i++) {
                String title = "Запись " + i;
                expectedTitles.add(title);

                Future<Void> future = executor.submit(() -> {
                    ready.countDown();
                    start.await();

                    AggregatedRecord record = createRecord(title);

                    storage.save(path, List.of(record), true);

                    return null;
                });

                futures.add(future);
            }

            try {
                assertTrue(ready.await(5, TimeUnit.SECONDS));
            } finally {
                start.countDown();
            }

            for (Future<Void> future : futures) {
                future.get(5, TimeUnit.SECONDS);
            }
        }

        List<AggregatedRecord> records = storage.read(path);

        assertEquals(threadCount, records.size());

        Set<String> actualTitles = new HashSet<>();

        for (AggregatedRecord record : records) {
            actualTitles.add(record.getTitle());
        }

        assertEquals(expectedTitles, actualTitles);
    }

    private AggregatedRecord createRecord(String title) {
        return new AggregatedRecord(
                "wikipedia",
                "place",
                title,
                Instant.now(),
                Map.of("id", "123", "description", "Достопримечательность")
        );
    }
}