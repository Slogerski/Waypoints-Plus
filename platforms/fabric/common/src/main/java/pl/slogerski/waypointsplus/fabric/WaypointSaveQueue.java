package pl.slogerski.waypointsplus.fabric;

import org.slf4j.LoggerFactory;
import pl.slogerski.waypointsplus.core.Waypoint;

import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.BiPredicate;
import java.util.function.Predicate;

final class WaypointSaveQueue {
    record Snapshot(String serverKey, List<Waypoint> waypoints) {
        Snapshot {
            waypoints = List.copyOf(waypoints);
        }
    }

    private final ExecutorService worker = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "Waypoints Plus file writer");
        thread.setDaemon(true);
        return thread;
    });
    private final BiPredicate<Path, List<Waypoint>> writer;
    private final Predicate<Path> conflicted;
    private final Map<Path, Snapshot> pending = new LinkedHashMap<>();
    private final Map<Path, Retry> retries = new LinkedHashMap<>();
    private record Retry(int delay, long due) { }
    private final Map<Path, CompletableFuture<Boolean>> running = new LinkedHashMap<>();
    private CompletableFuture<Void> backupTask;

    WaypointSaveQueue(BiPredicate<Path, List<Waypoint>> writer) {
        this(writer, file -> false);
    }

    WaypointSaveQueue(BiPredicate<Path, List<Waypoint>> writer, Predicate<Path> conflicted) {
        this.writer = writer;
        this.conflicted = conflicted;
    }

    synchronized Snapshot latest(Path file) {
        return pending.get(file);
    }

    synchronized CompletableFuture<Boolean> save(Path file, String serverKey, List<Waypoint> values) {
        if (worker.isShutdown()) return CompletableFuture.completedFuture(writer.test(file, values));
        pending.put(file, new Snapshot(serverKey, values));
        retries.remove(file);
        return schedule(file);
    }

    private CompletableFuture<Boolean> schedule(Path file) {
        return running.computeIfAbsent(file, key -> CompletableFuture.supplyAsync(() -> drain(key), worker));
    }

    private boolean drain(Path file) {
        while (true) {
            Snapshot snapshot = latest(file);
            boolean written;
            try {
                written = writer.test(file, snapshot.waypoints());
            } catch (RuntimeException error) {
                LoggerFactory.getLogger("Waypoints Plus").error("Could not save {}. Will retry.", file, error);
                written = false;
            }
            synchronized (this) {
                if (pending.get(file) != snapshot) continue;
                if (written || conflicted.test(file)) {
                    pending.remove(file);
                    retries.remove(file);
                } else {
                    Retry last = retries.get(file);
                    int delay = last == null ? 1 : Math.min(60, last.delay * 2);
                    retries.put(file, new Retry(delay, System.nanoTime() + TimeUnit.SECONDS.toNanos(delay)));
                }
                running.remove(file);
                return written;
            }
        }
    }

    synchronized void retry(long now) {
        if (worker.isShutdown()) return;
        for (var entry : retries.entrySet()) {
            if (now - entry.getValue().due >= 0) schedule(entry.getKey());
        }
    }

    synchronized void retryBackups(DataBackups backups) {
        if (worker.isShutdown() || backupTask != null && !backupTask.isDone()) return;
        backupTask = CompletableFuture.runAsync(() -> backups.retry(false), worker);
    }

    boolean flush() {
        CompletableFuture<Void> barrier;
        synchronized (this) {
            if (worker.isShutdown()) return pending.isEmpty();
            for (Path file : pending.keySet()) schedule(file);
            barrier = CompletableFuture.runAsync(() -> { }, worker);
        }
        barrier.join();
        synchronized (this) {
            return pending.isEmpty();
        }
    }

    void close() {
        if (!flush()) LoggerFactory.getLogger("Waypoints Plus").error("Some waypoint files could not be saved at shutdown.");
        worker.shutdown();
    }
}
