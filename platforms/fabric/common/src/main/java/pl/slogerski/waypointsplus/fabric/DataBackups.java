package pl.slogerski.waypointsplus.fabric;

import com.google.gson.JsonObject;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

final class DataBackups {
    @FunctionalInterface
    interface Validator {
        int check(byte[] data) throws IOException;
    }

    enum Issue { WRITE, CONFLICT, BACKUP, FOLDER, MIGRATION, AMBIGUOUS }

    record Copy(Path path, String hash, int count, long timestamp) { }
    record Problem(Path file, String server, Validator validator, String original, List<Copy> copies,
                   SchemaVersion newer, Issue issue) {
        boolean needsUpdate() { return newer != null; }
    }

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS");
    private static final int LIMIT = 64 * 1024 * 1024;
    private final Map<Path, Problem> pending = new LinkedHashMap<>();
    private final Map<Path, Issue> failures = new LinkedHashMap<>();
    private final Map<Path, Retry> retries = new ConcurrentHashMap<>();
    private final Map<Path, Verified> verified = new ConcurrentHashMap<>();
    private record Retry(String digest, Validator validator, int count, int delay, long due) { }
    final DataWrites writes;
    private final Path warnings;

    DataBackups(Path directory) {
        writes = new DataWrites(directory);
        warnings = directory.resolve("schema-warnings.json");
    }

    private static Path latest(Path file) {
        return file.resolveSibling(file.getFileName() + ".backup");
    }

    private static Path previous(Path file) {
        return file.resolveSibling(file.getFileName() + ".backup.old");
    }

    private static Path checksums(Path file) {
        return file.resolveSibling(file.getFileName() + ".backup.sha256");
    }

    private static Path spareIndex(Path file) {
        return file.resolveSibling(file.getFileName() + ".backup.sha256.old");
    }

    private static List<String> readIndex(Path index) throws IOException {
        if (missing(index)) return List.of();
        if (Files.size(index) > 256) throw new IOException("Unexpected backup index size: " + index);
        return new String(read(index), StandardCharsets.US_ASCII).lines().toList();
    }

    private record Index(List<String> first, List<String> second) {
        static Index load(Path file) throws IOException {
            return new Index(readIndex(checksums(file)), readIndex(spareIndex(file)));
        }

        boolean contains(String digest) {
            return first.contains(digest) || second.contains(digest);
        }

        boolean complete(String digest) {
            return first.contains(digest) && second.contains(digest);
        }
    }

    private static boolean contains(Path index, String digest) {
        try {
            return readIndex(index).contains(digest);
        } catch (IOException | RuntimeException error) {
            return false;
        }
    }

    private static String verify(Path file, byte[] bytes) throws IOException {
        String digest = hash(bytes);
        if (!contains(checksums(file), digest) && !contains(spareIndex(file), digest)) {
            throw new IOException("Backup checksum mismatch");
        }
        return digest;
    }

    private static void publish(Path file, String index) throws IOException {
        byte[] bytes = index.getBytes(StandardCharsets.US_ASCII);
        replace(spareIndex(file), bytes);
        replace(checksums(file), bytes);
    }

    static boolean hasBackup(Path file) {
        return !missing(latest(file)) || !missing(previous(file));
    }

    private static boolean missing(Path file) {
        return Files.notExists(file, LinkOption.NOFOLLOW_LINKS);
    }

    static byte[] read(Path file) throws IOException {
        if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) throw new IOException("Not a regular file: " + file);
        long size = Files.size(file);
        if (size > LIMIT) throw new IOException("File too large: " + file);
        try (var stream = Files.newInputStream(file, LinkOption.NOFOLLOW_LINKS)) {
            byte[] data = new byte[(int) size];
            if (stream.readNBytes(data, 0, data.length) != size || stream.read() != -1) throw new IOException("File changed during read");
            return data;
        }
    }

    static boolean absent(Path file) throws IOException {
        if (!missing(file)) return false;
        if (hasBackup(file)) throw new IOException("Original file missing: " + file);
        return true;
    }

    static String hash(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }

    static String fingerprint(Path file) throws IOException {
        return missing(file) ? "" : hash(read(file));
    }

    static void checkpoint(Path file, byte[] data, Validator validator, boolean saved) throws IOException {
        int count = validator.check(data);
        if (!saved && count != 0 && !missing(latest(file))) return;
        if (!saved && count == 0) {
            if (hasBackup(file)) verify(file, data);
            return;
        }
        rotate(file, data, validator, count, hash(data), false, null);
    }

    static void saved(Path file, byte[] data, Validator validator, int count) throws IOException {
        rotate(file, data, validator, count, hash(data), true, null);
    }

    static void beforeEmpty(Path file, byte[] empty, Validator validator) throws IOException {
        byte[] original = read(file);
        int count = validator.check(original);
        if (count != 0) saved(file, original, validator, count);
        saved(file, empty, validator, 0);
    }

    private record Snapshot(byte[] bytes, String digest) { }
    private record Verified(String current, String old) {
        boolean contains(String digest) {
            return digest.equals(current) || digest.equals(old);
        }
    }

    private static Snapshot snapshot(Path path, Index index, Validator validator, boolean repair,
                                     byte[] data, String digest, Verified known) throws IOException {
        if (missing(path)) return null;
        byte[] bytes = read(path);
        boolean same = Arrays.equals(bytes, data);
        String actual = same ? digest : hash(bytes);
        if (!index.contains(actual)) {
            if (!repair) throw new IOException("Backup checksum mismatch");
            Path archive = path.resolveSibling(path.getFileName() + ".corrupted-" + DATE.format(LocalDateTime.now()));
            if (!Arrays.equals(bytes, read(path))) throw new IOException("Backup changed during repair");
            Files.move(path, archive);
            return null;
        }
        if (!same && (known == null || !known.contains(actual)) && validator.check(bytes) == 0) {
            throw new IOException("Empty previous snapshot");
        }
        return new Snapshot(bytes, actual);
    }

    private void update(Path file, byte[] data, Validator validator, int count, String digest) throws IOException {
        verified.put(file, rotate(file, data, validator, count, digest, true, verified.get(file)));
    }

    private static Verified rotate(Path file, byte[] data, Validator validator, int count, String digest,
                                   boolean repair, Verified known) throws IOException {
        Path current = latest(file);
        Path old = previous(file);
        if (count == 0 && !hasBackup(file)) return new Verified(null, null);
        Index hashes = Index.load(file);
        Snapshot last = snapshot(current, hashes, validator, repair, data, digest, known);
        Snapshot prior = snapshot(old, hashes, validator, repair, data, digest, known);
        boolean unchanged = last != null && last.digest.equals(digest);
        String oldDigest = prior == null ? null : prior.digest;
        if (unchanged && hashes.complete(digest) && (prior == null || hashes.complete(prior.digest))) {
            return new Verified(digest, oldDigest);
        }
        String index = digest;
        if (last != null && !unchanged) index += "\n" + last.digest;
        if (prior != null && !prior.digest.equals(digest) && (last == null || !prior.digest.equals(last.digest))) {
            index += "\n" + prior.digest;
        }
        publish(file, index);
        if (count == 0) return new Verified(last == null ? null : last.digest, oldDigest);
        if (unchanged) return new Verified(digest, oldDigest);
        Path staged = temporary(current);
        boolean rotated = false;
        try {
            writeNew(staged, data);
            if (last != null) {
                var time = Files.getLastModifiedTime(current);
                replace(old, last.bytes);
                rotated = true;
                Files.setLastModifiedTime(old, time);
            }
            move(staged, current);
            return new Verified(digest, last == null ? oldDigest : last.digest);
        } catch (IOException | RuntimeException error) {
            if (rotated && prior != null) {
                try {
                    if (Arrays.equals(read(old), last.bytes) && Arrays.equals(read(current), last.bytes)) replace(old, prior.bytes);
                } catch (IOException | RuntimeException rollback) {
                    error.addSuppressed(rollback);
                }
            }
            throw error;
        } finally {
            Files.deleteIfExists(staged);
        }
    }

    boolean save(Path file, byte[] data, Validator validator) {
        try {
            String digest = hash(data);
            writes.locked(() -> {
                if (writes.unchanged(file, digest)) {
                    resolved(file, Issue.WRITE);
                    return;
                }
                int count = validator.check(data);
                writes.commit(file, data, digest, validator, count);
                committed(file, data, validator, count, digest);
            });
            return true;
        } catch (IOException | RuntimeException error) {
            warn(file, null, writes.conflicted(file) ? Issue.CONFLICT : Issue.WRITE, error);
            return false;
        }
    }

    void committed(Path file, byte[] data, Validator validator, int count, String digest) {
        resolved(file, Issue.WRITE);
        try {
            if (count != 0) update(file, data, validator, count, digest);
            else verified.remove(file);
            retries.remove(file);
            resolved(file, Issue.BACKUP);
        } catch (IOException | RuntimeException error) {
            defer(file, digest, validator, count, 1, error);
        }
    }

    private synchronized void resolved(Path file, Issue issue) {
        if (failures.remove(file, issue)) {
            Problem problem = pending.get(file);
            if (problem != null && problem.issue() == issue) pending.remove(file);
        }
    }

    private void defer(Path file, String digest, Validator validator, int count, int delay, Exception error) {
        retries.put(file, new Retry(digest, validator, count, delay, System.nanoTime() + TimeUnit.SECONDS.toNanos(delay)));
        warn(file, null, Issue.BACKUP, error);
    }

    boolean retryDue(long now) {
        if (retries.isEmpty()) return false;
        for (Retry retry : retries.values()) if (now - retry.due >= 0) return true;
        return false;
    }

    boolean retry(boolean force) {
        if (retries.isEmpty()) return true;
        retries.forEach((file, retry) -> {
            if (!force && System.nanoTime() - retry.due < 0) return;
            try {
                writes.locked(() -> {
                    if (retries.get(file) != retry) return;
                    byte[] data = read(file);
                    if (!hash(data).equals(retry.digest)) throw new IOException("Original changed before backup retry");
                    update(file, data, retry.validator, retry.count, retry.digest);
                    retries.remove(file, retry);
                    resolved(file, Issue.BACKUP);
                });
            } catch (IOException | RuntimeException error) {
                int delay = Math.min(60, retry.delay * 2);
                retries.replace(file, retry, new Retry(retry.digest, retry.validator, retry.count,
                        delay, System.nanoTime() + TimeUnit.SECONDS.toNanos(delay)));
            }
        });
        return retries.isEmpty();
    }

    void warn(Path file, String server, Issue issue, Exception error) {
        synchronized (this) {
            if (failures.put(file, issue) == issue) return;
            LoggerFactory.getLogger("Waypoints Plus").warn("Storage problem for {}", file, error);
            pending.put(file, new Problem(file, server, null, null, List.of(), null, issue));
        }
    }

    void absentFile(Path file) {
        writes.loaded(file, "");
        clear(file);
    }

    private void clear(Path file) {
        retries.remove(file);
        verified.remove(file);
        synchronized (this) {
            pending.remove(file);
            failures.remove(file);
        }
    }

    private static List<Copy> copies(Path file, Validator validator) {
        List<Copy> copies = new ArrayList<>();
        for (Path path : List.of(latest(file), previous(file))) {
            if (missing(path)) continue;
            try {
                byte[] data = read(path);
                String digest = verify(file, data);
                int count = validator.check(data);
                if (count != 0) copies.add(new Copy(path, digest, count, Files.getLastModifiedTime(path).toMillis()));
            } catch (IOException | RuntimeException invalid) {
                LoggerFactory.getLogger("Waypoints Plus").warn("Cannot use backup {}", path, invalid);
            }
        }
        return List.copyOf(copies);
    }

    void report(Path file, String server, Validator validator, Exception cause) {
        LoggerFactory.getLogger("Waypoints Plus").warn("Cannot load {}; writes blocked", file, cause);
        List<Copy> copies = List.of();
        String original = null;
        SchemaVersion newer = null;
        try {
            if (missing(file)) original = "";
            else {
                byte[] data = read(file);
                original = hash(data);
                newer = SchemaVersion.newer(file, server, data);
            }
            copies = copies(file, validator);
        } catch (IOException | RuntimeException unreadable) {
            LoggerFactory.getLogger("Waypoints Plus").warn("Cannot safely replace {}", file, unreadable);
        }
        Problem problem = new Problem(file, server, validator, original, copies, newer, null);
        boolean show = !problem.needsUpdate() || !muted(problem);
        synchronized (this) {
            pending.remove(file);
            if (show) pending.put(file, problem);
        }
    }

    private JsonObject preferences() throws IOException {
        if (missing(warnings)) return new JsonObject();
        if (Files.size(warnings) > 1024 * 1024) throw new IOException("Too many schema preferences");
        return BackupValidation.parse(read(warnings)).getAsJsonObject();
    }

    private String preferenceKey(Problem problem) {
        return warnings.getParent().relativize(problem.file()).toString().replace('\\', '/')
                + ":" + problem.newer().supported();
    }

    private boolean muted(Problem problem) {
        try {
            var value = preferences().get(preferenceKey(problem));
            return value != null && value.getAsInt() == problem.newer().found();
        } catch (IOException | RuntimeException error) {
            return false;
        }
    }

    boolean mute(Problem problem) {
        if (!problem.needsUpdate()) return false;
        try {
            if (!fingerprint(problem.file()).equals(problem.original())) return false;
            JsonObject saved = preferences();
            saved.addProperty(preferenceKey(problem), problem.newer().found());
            replace(warnings, saved.toString().getBytes(StandardCharsets.UTF_8));
            clear(problem.file());
            return true;
        } catch (IOException | RuntimeException error) {
            LoggerFactory.getLogger("Waypoints Plus").warn("Could not save schema warning preference", error);
            return false;
        }
    }

    void accepted(Path file, byte[] data, Validator validator, int count, boolean migrating) throws IOException {
        clear(file);
        String digest = hash(data);
        try {
            if (count == 0) {
                if (hasBackup(file)) verify(file, data);
            } else {
                writes.locked(() -> {
                    if (!digest.equals(fingerprint(file))) throw new IOException("Data changed while loading");
                    update(file, data, validator, count, digest);
                });
            }
        } catch (IOException | RuntimeException error) {
            if (migrating || count == 0) throw new IOException("Cannot verify original data", error);
            defer(file, digest, validator, count, 1, error);
        }
        writes.loaded(file, digest);
    }

    synchronized boolean hasPending() {
        return !pending.isEmpty();
    }

    synchronized Problem pollUpdate() {
        var entries = pending.values().iterator();
        while (entries.hasNext()) {
            Problem problem = entries.next();
            if (problem.needsUpdate() && problem.server() == null) {
                entries.remove();
                return problem;
            }
        }
        return null;
    }

    synchronized Problem poll() {
        if (pending.isEmpty()) return null;
        return pending.remove(pending.keySet().iterator().next());
    }

    private static byte[] checkedCopy(Problem problem, Copy copy) throws IOException {
        Path file = problem.file();
        if (!problem.copies().contains(copy) || problem.original() == null) throw new IOException("Invalid selection");
        byte[] source = read(copy.path());
        if (!verify(file, source).equals(copy.hash()) || problem.validator().check(source) != copy.count()) {
            throw new IOException("Backup changed");
        }
        return source;
    }

    static synchronized void downgrade(Problem problem, byte[] defaults) throws IOException {
        if (!problem.needsUpdate()) throw new IOException("Not a newer schema");
        Path file = problem.file();
        byte[] original = read(file);
        if (!hash(original).equals(problem.original())
                || !problem.newer().equals(SchemaVersion.newer(file, problem.server(), original))) {
            throw new IOException("Original changed");
        }
        if (!copies(file, problem.validator()).equals(problem.copies())) throw new IOException("Backup selection changed");
        byte[] source = problem.copies().isEmpty() ? defaults : checkedCopy(problem, problem.copies().get(0));
        if (source == null) throw new IOException("No compatible data");
        problem.validator().check(source);
        Path recovery = file.resolveSibling("recovery");
        if (missing(recovery)) Files.createDirectory(recovery);
        if (!Files.isDirectory(recovery, LinkOption.NOFOLLOW_LINKS)) throw new IOException("Invalid recovery folder");
        Path archive = Files.createDirectory(recovery.resolve(file.getFileName() + ".v" + problem.newer().found()
                + "-" + DATE.format(LocalDateTime.now())));
        Path staged = temporary(file);
        List<Path> archived = new ArrayList<>();
        try {
            writeNew(staged, source);
            writeNew(archive.resolve(file.getFileName()), original);
            for (Path path : List.of(latest(file), previous(file), checksums(file), spareIndex(file))) {
                if (missing(path)) continue;
                writeNew(archive.resolve(path.getFileName()), read(path));
                archived.add(path);
            }
            if (!problem.original().equals(fingerprint(file)) || !copies(file, problem.validator()).equals(problem.copies())) {
                throw new IOException("Data changed during recovery");
            }
            for (Path path : archived) {
                if (Files.mismatch(path, archive.resolve(path.getFileName())) != -1) throw new IOException("Backup changed");
                Files.delete(path);
            }
            if (!problem.original().equals(fingerprint(file))) throw new IOException("Original changed");
            move(staged, file);
        } catch (IOException | RuntimeException error) {
            for (Path path : archived) {
                if (!missing(path)) continue;
                try {
                    writeNew(path, read(archive.resolve(path.getFileName())));
                } catch (IOException | RuntimeException rollback) {
                    error.addSuppressed(rollback);
                }
            }
            throw error;
        } finally {
            Files.deleteIfExists(staged);
        }
    }

    static void restore(Problem problem, Copy copy) throws IOException {
        if (problem.needsUpdate()) throw new IOException("Downgrade requires confirmation");
        Path file = problem.file();
        byte[] source = checkedCopy(problem, copy);
        if (!problem.original().isEmpty()) {
            byte[] damaged = read(file);
            if (!problem.original().equals(hash(damaged))) throw new IOException("Original changed");
            Path archive = file.resolveSibling(file.getFileName() + ".corrupted-" + DATE.format(LocalDateTime.now()));
            writeNew(archive, damaged);
        }
        Path staged = temporary(file);
        try {
            writeNew(staged, source);
            if (!problem.original().equals(fingerprint(file))) throw new IOException("Original changed");
            move(staged, file);
            if (copy.path().equals(previous(file)) && problem.copies().size() == 1) {
                repairLatest(file, source);
            }
        } finally {
            Files.deleteIfExists(staged);
        }
    }

    private static void repairLatest(Path file, byte[] source) {
        Path current = latest(file);
        try {
            if (!missing(current)) {
                byte[] damaged = read(current);
                try {
                    verify(file, damaged);
                    return;
                } catch (IOException mismatch) {
                    verify(file, source);
                    Path archive = current.resolveSibling(current.getFileName() + ".corrupted-" + DATE.format(LocalDateTime.now()));
                    writeNew(archive, damaged);
                    if (!Arrays.equals(damaged, read(current))) return;
                }
            }
            replace(current, source);
        } catch (IOException | RuntimeException error) {
            LoggerFactory.getLogger("Waypoints Plus").warn("Could not repair backup for {}", file, error);
        }
    }

    static void writeNew(Path path, byte[] bytes) throws IOException {
        try (var channel = FileChannel.open(path, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE)) {
            ByteBuffer data = ByteBuffer.wrap(bytes);
            while (data.hasRemaining()) channel.write(data);
            channel.force(true);
        }
        if (!Arrays.equals(bytes, read(path))) throw new IOException("Verification failed: " + path);
    }

    private static Path temporary(Path file) {
        return file.resolveSibling(file.getFileName() + "." + java.util.UUID.randomUUID() + ".tmp");
    }

    static void move(Path temporary, Path file) throws IOException {
        Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
    }

    static void replace(Path file, byte[] data) throws IOException {
        Path temporary = temporary(file);
        try {
            writeNew(temporary, data);
            move(temporary, file);
        } finally {
            Files.deleteIfExists(temporary);
        }
    }
}
