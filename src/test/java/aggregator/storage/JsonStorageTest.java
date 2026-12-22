package aggregator.storage;

import aggregator.model.AggregatedRecord;
import com.google.gson.GsonBuilder;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

class JsonStorageTest {
    @TempDir
    Path tempDir_;

    private JsonStorage storage_;
    private Path path_;

    @BeforeEach
    void setUp() {
        storage_ = new JsonStorage(new GsonBuilder().setPrettyPrinting().create());

        path_ = tempDir_.resolve("test.json");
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

    @Test
    void testSaveAndRead() throws IOException {
        AggregatedRecord record = createRecord("Эрмитаж");

        storage_.save(path_, List.of(record), false);

        assertTrue(Files.exists(path_));

        List< AggregatedRecord > records = storage_.read(path_);

        assertEquals(1, records.size());

        AggregatedRecord result = records.getFirst();

        assertEquals(record.getSource(), result.getSource());
        assertEquals(record.getCategory(), result.getCategory());
        assertEquals(record.getTitle(), result.getTitle());
        assertEquals(record.getFetchedAt(), result.getFetchedAt());
        assertEquals(record.getAttributes(), result.getAttributes());
    }

    @Test
    void testAppend() throws IOException {
        AggregatedRecord first = createRecord("Эрмитаж");
        AggregatedRecord second = createRecord("Казанский собор");

        storage_.save(path_, List.of(first), false);
        storage_.save(path_, List.of(second), true);

        List< AggregatedRecord > records = storage_.read(path_);

        assertEquals(2, records.size());
        assertEquals("Эрмитаж", records.getFirst().getTitle());
        assertEquals("Казанский собор", records.get(1).getTitle());
    }

    @Test
    void testOverwrite() throws IOException {
        AggregatedRecord first = createRecord("Эрмитаж");
        AggregatedRecord second = createRecord("Казанский собор");

        storage_.save(path_, List.of(first), false);
        storage_.save(path_, List.of(second), false);

        List< AggregatedRecord > records = storage_.read(path_);

        assertEquals(1, records.size());
        assertEquals("Казанский собор", records.getFirst().getTitle());
    }

    @Test
    void testAppendToNewFile() throws IOException {
        AggregatedRecord record = createRecord("Эрмитаж");

        storage_.save(path_, List.of(record), true);

        assertTrue(Files.exists(path_));

        List< AggregatedRecord > records = storage_.read(path_);

        assertEquals(1, records.size());
        assertEquals("Эрмитаж", records.getFirst().getTitle());
    }

    @Test
    void testAppendToEmptyFile() throws IOException {
        Files.createFile(path_);

        storage_.save(path_, List.of(createRecord("Эрмитаж")), true);

        List< AggregatedRecord > records = storage_.read(path_);

        assertEquals(1, records.size());
    }

    @Test
    void testSaveEmptyList() throws IOException {
        storage_.save(path_, List.of(), false);

        assertTrue(Files.exists(path_));
        assertTrue(storage_.read(path_).isEmpty());

        String json = Files.readString(path_);

        assertEquals("[]", json.trim());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{}",
            "null",
            "[123]",
            "[{}]",
            "[null]",
            "{invalid"
    })
    void testInvalidJson(String json) throws IOException {
        Files.writeString(path_, json);

        assertThrows(IOException.class, () -> storage_.read(path_));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "null",
            "123",
            "[]",
            "{\"id\": null}",
            "{\"id\": 123}"
    })
    void testInvalidAttributes(String attributes) throws IOException {
        String json = """
            [
              {
                "source": "wikipedia",
                "category": "place",
                "title": "Эрмитаж",
                "fetchedAt": "2026-11-20T10:00:00Z",
                "attributes": %s
              }
            ]
            """.formatted(attributes);

        Files.writeString(path_, json);

        assertThrows(IOException.class, () -> storage_.read(path_));
    }

    @Test
    void testInvalidDate() throws IOException {
        String json = """
            [
              {
                "source": "wikipedia",
                "category": "place",
                "title": "Эрмитаж",
                "fetchedAt": "invalid-date",
                "attributes": {}
              }
            ]
            """;

        Files.writeString(path_, json);

        assertThrows(IOException.class, () -> storage_.read(path_));
    }

    @Test
    void testAppendToInvalidFile() throws IOException {
        String original = "{invalid";

        Files.writeString(path_, original);

        AggregatedRecord record = createRecord("Эрмитаж");

        assertThrows(IOException.class, () -> storage_.save(path_, List.of(record), true));

        assertEquals(original, Files.readString(path_));
    }

    @Test
    void testNoTemporaryFilesAfterSave() throws IOException {
        storage_.save(path_, List.of(createRecord("Эрмитаж")), false);

        storage_.save(path_, List.of(createRecord("Казанский собор")), true);

        assertTrue(Files.exists(path_));

        try (Stream< Path > files = Files.list(tempDir_)) {
            assertEquals(1, files.count());
        }
    }

    @Test
    void testReadNonExistentFile() {
        assertThrows(NoSuchFileException.class, () -> storage_.read(path_));
    }
}