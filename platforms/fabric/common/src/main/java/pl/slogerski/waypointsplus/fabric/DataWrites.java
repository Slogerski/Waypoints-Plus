package pl.slogerski.waypointsplus.fabric;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Arrays;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

final class DataWrites {
    @FunctionalInterface
    interface Operation {
        void run() throws IOException;
    }

    private final Path directory;
    private final Map<Path, String> revisions = new ConcurrentHashMap<>();
    private final Set<Path> conflicts = ConcurrentHashMap.newKeySet();

    DataWrites(Path directory) {
        this.directory = directory;
    }

    void loaded(Path file, String digest) {
        revisions.put(file, digest);
        conflicts.remove(file);
    }

    boolean conflicted(Path file) {
        return conflicts.contains(file);
    }

    boolean hasConflicts() {
        return !conflicts.isEmpty();
    }

    void locked(Operation operation) throws IOException {
        synchronized (DataWrites.class) {
            Files.createDirectories(directory);
            try (FileChannel channel = FileChannel.open(directory.resolve(".write.lock"),
                    StandardOpenOption.CREATE, StandardOpenOption.WRITE, LinkOption.NOFOLLOW_LINKS);
                 var lock = channel.tryLock()) {
                if (lock == null) throw new IOException("Another instance is saving data");
                operation.run();
            }
        }
    }

    private void conflict(Path file, byte[] data) throws IOException {
        Path recovery = file.resolveSibling("recovery");
        if (Files.notExists(recovery, LinkOption.NOFOLLOW_LINKS)) Files.createDirectory(recovery);
        if (!Files.isDirectory(recovery, LinkOption.NOFOLLOW_LINKS)) throw new IOException("Invalid recovery folder");
        Path copy = recovery.resolve(file.getFileName() + ".conflict-" + DataBackups.hash(data) + ".json");
        if (Files.notExists(copy, LinkOption.NOFOLLOW_LINKS)) DataBackups.replace(copy, data);
        if (!Arrays.equals(data, DataBackups.read(copy))) throw new IOException("Conflict copy not verified");
        conflicts.add(file);
        throw new IOException("File changed on disk; local version saved in " + copy);
    }

    boolean unchanged(Path file, String digest) throws IOException {
        return digest.equals(revisions.get(file)) && !conflicted(file) && digest.equals(DataBackups.fingerprint(file));
    }

    void commit(Path file, byte[] data, String digest, DataBackups.Validator validator, int count) throws IOException {
        String expected = revisions.getOrDefault(file, "");
        Path staged = file.resolveSibling(file.getFileName() + "." + java.util.UUID.randomUUID() + ".tmp");
        try {
            DataBackups.writeNew(staged, data);
            String actual = DataBackups.fingerprint(file);
            if (conflicted(file) || (!actual.equals(expected) && !actual.equals(digest))) conflict(file, data);
            if (!actual.equals(digest)) {
                if (count == 0 && !actual.isEmpty()) {
                    DataBackups.beforeEmpty(file, data, validator);
                    if (!actual.equals(DataBackups.fingerprint(file))) conflict(file, data);
                }
                DataBackups.move(staged, file);
            }
            revisions.put(file, digest);
        } finally {
            Files.deleteIfExists(staged);
        }
    }
}
