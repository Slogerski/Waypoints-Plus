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
import java.util.function.BiPredicate;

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
    private final Map<Path, Snapshot> pending = new LinkedHashMap<>();
    private final Map<Path, CompletableFuture<Boolean>> running = new LinkedHashMap<>();

    WaypointSaveQueue(BiPredicate<Path, List<Waypoint>> writer) {
        this.writer = writer;
    }

    synchronized Snapshot latest(Path file) {
        return pending.get(file);
    }

    synchronized CompletableFuture<Boolean> save(Path file, String serverKey, List<Waypoint> values) {
        if (worker.isShutdown()) return CompletableFuture.completedFuture(writer.test(file, values));
        pending.put(file, new Snapshot(serverKey, values));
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
                if (written) pending.remove(file);
                running.remove(file);
                return written;
            }
        }
    }

    synchronized void retry() {
        if (worker.isShutdown()) return;
        for (Path file : pending.keySet()) schedule(file);
    }

    boolean flush() {
        CompletableFuture<?>[] tasks;
        synchronized (this) {
            if (pending.isEmpty()) return true;
            retry();
            tasks = running.values().toArray(CompletableFuture<?>[]::new);
        }
        CompletableFuture.allOf(tasks).join();
        synchronized (this) {
            return pending.isEmpty();
        }
    }

    void close() {
        if (!flush()) LoggerFactory.getLogger("Waypoints Plus").error("Some waypoint files could not be saved at shutdown.");
        worker.shutdown();
    }
}
