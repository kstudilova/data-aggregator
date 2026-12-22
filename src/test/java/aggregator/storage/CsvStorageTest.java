package aggregator.storage;

import aggregator.model.AggregatedRecord;
import com.google.gson.GsonBuilder;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class CsvStorageTest {
    @TempDir
    Path tempDir_;

    private CsvStorage storage_;
    private Path path_;

    @BeforeEach
    void setUp() {
        storage_ = new CsvStorage(
                new GsonBuilder().setPrettyPrinting().create()
        );

        path_ = tempDir_.resolve("test.csv");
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
    void testHeaderWrittenOnce() throws IOException {
        storage_.save(path_, List.of(createRecord("Эрмитаж")), false);
        storage_.save(path_, List.of(createRecord("Казанский собор")), true);
        storage_.save(path_, List.of(createRecord("Исаакиевский собор")), true);

        List< String > lines = Files.readAllLines(path_);

        String header = "source,category,title,fetchedAt,attributes";

        long headerCount = lines.stream().filter(line -> line.equals(header)).count();

        assertEquals(1, headerCount);
    }

    @Test
    void testAppendToEmptyFile() throws IOException {
        Files.createFile(path_);

        storage_.save(path_, List.of(createRecord("Эрмитаж")), true);

        List< AggregatedRecord > records = storage_.read(path_);

        assertEquals(1, records.size());
    }

    @Test
    void testInvalidHeader() throws IOException {
        String csv = """
            source,title,category
            """;

        Files.writeString(path_, csv);

        assertThrows(IOException.class, () -> storage_.read(path_));
    }

    @Test
    void testInvalidColumnCount() throws IOException {
        String csv = """
            source,category,title,fetchedAt,attributes
            wikipedia,place,Эрмитаж
            """;

        Files.writeString(path_, csv);

        assertThrows(IOException.class, () -> storage_.read(path_));
    }

    @Test
    void testInvalidDate() throws IOException {
        String csv = """
            source,category,title,fetchedAt,attributes
            wikipedia,place,Эрмитаж,invalid-date,{}
            """;

        Files.writeString(path_, csv);

        assertThrows(IOException.class, () -> storage_.read(path_));
    }

    @Test
    void testInvalidAttributes() throws IOException {
        String csv = """
            source,category,title,fetchedAt,attributes
            wikipedia,place,Эрмитаж,2026-11-20T10:00:00Z,{invalid
            """;

        Files.writeString(path_, csv);

        assertThrows(IOException.class, () -> storage_.read(path_));
    }

    @Test
    void testNullAttributes() throws IOException {
        String csv = """
            source,category,title,fetchedAt,attributes
            wikipedia,place,Эрмитаж,2026-11-20T10:00:00Z,null
            """;

        Files.writeString(path_, csv);

        assertThrows(IOException.class, () -> storage_.read(path_));
    }

    @Test
    void testReadNonExistentFile() {
        assertThrows(NoSuchFileException.class, () -> storage_.read(path_));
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