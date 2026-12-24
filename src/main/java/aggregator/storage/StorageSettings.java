package aggregator.storage;

import java.nio.file.Path;

public record StorageSettings(RecordStorage storage, Path path, String format) {
}