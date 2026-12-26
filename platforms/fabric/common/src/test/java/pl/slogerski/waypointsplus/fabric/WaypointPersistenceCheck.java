package pl.slogerski.waypointsplus.fabric;

import com.google.gson.GsonBuilder;
import pl.slogerski.waypointsplus.core.Waypoint;

import java.io.IOException;
import java.io.StringReader;
import java.io.StringWriter;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

final class WaypointPersistenceCheck {
    private WaypointPersistenceCheck() { }

    static void run() throws IOException {
        var gson = new GsonBuilder().registerTypeAdapter(Waypoint.class, new WaypointGsonAdapter())
                .setPrettyPrinting().create();
        var codec = new WaypointFile(gson);
        var point = new Waypoint(UUID.randomUUID(), "Home <1>", "test", "Base", "minecraft:overworld",
                30, 70, -5, "FF00FF00", WaypointPreset.SINGLE_ICON_ID, "minecraft:diamond");
        var values = List.of(point);
        StringWriter output = new StringWriter();
        codec.write(output, values);
        DataBackupsCheck.run(output.toString());
        WaypointFoldersCheck.run(output.toString(), point);
        SchemaFallbackCheck.run(output.toString());
        StorageRecoveryCheck.main(new String[0]);
        var loaded = codec.read(new StringReader(output.toString()));
        require(loaded.schema() == WaypointStyleMigration.WAYPOINT_SCHEMA && loaded.waypoints().equals(values));
        String array = gson.toJson(values);
        require(codec.read(new StringReader(array)).schema() == 0);
        require(codec.read(new StringReader("{\"extra\":[1],\"waypoints\":" + array
                + ",\"schemaVersion\":2}")).waypoints().equals(values));
        for (String invalid : List.of("{}", "[null]", "{\"waypoints\":null}", "[] []",
                "{\"waypoints\":[],\"schemaVersion\":99}", "{\"schemaVersion\":1.5,\"waypoints\":[]}")) {
            try {
                codec.read(new StringReader(invalid));
                throw new AssertionError("Invalid data accepted: " + invalid);
            } catch (IOException | RuntimeException expected) { }
        }

        WaypointPreset original = WaypointPreset.designed();
        original.customized = true;
        WaypointPreset copy = new WaypointPreset(original);
        require(gson.toJson(original).equals(gson.toJson(copy)) && copy.customized);
        copy.label.enabled = false;
        copy.distance.vertical.offset++;
        copy.iconVertical.offset++;
        require(original.label.enabled && original.distance.vertical.offset != copy.distance.vertical.offset
                && original.iconVertical.offset != copy.iconVertical.offset);

        checkQueue(point);
        checkImport(point);
    }

    private static void checkImport(Waypoint point) {
        var json = WaypointTransfer.exportJson(List.of(point));
        require(WaypointPresetTransfer.importText(json.toString()).entries().get(0).x() == point.x());
        for (String value : List.of("12.9", "2147483648", "-2147483649", "4294967297", "\"123\"", "true")) {
            var invalid = json.deepCopy();
            invalid.getAsJsonArray("waypoints").get(0).getAsJsonObject().add("x", com.google.gson.JsonParser.parseString(value));
            rejectImport(invalid);
        }
        var schema = json.deepCopy();
        schema.addProperty("schemaVersion", 1.1);
        rejectImport(schema);
        var preset = json.deepCopy();
        preset.getAsJsonArray("waypoints").get(0).getAsJsonObject().addProperty("preset", "a".repeat(36));
        rejectImport(preset);
    }

    private static void rejectImport(com.google.gson.JsonObject json) {
        try {
            WaypointPresetTransfer.importText(json.toString());
            throw new AssertionError("Invalid import accepted");
        } catch (IllegalArgumentException expected) { }
    }

    private static void checkQueue(Waypoint point) {
        Path first = Path.of("first.json"), second = Path.of("second.json");
        var started = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var fail = new AtomicBoolean(true);
        var writes = new ArrayList<List<Waypoint>>();
        var queue = new WaypointSaveQueue((file, values) -> {
            if (file.equals(second)) return !fail.get();
            started.countDown();
            await(release);
            writes.add(values);
            return true;
        });
        try {
            var live = new ArrayList<>(List.of(point));
            var firstWrite = queue.save(first, "one", live);
            await(started);
            live.clear();
            queue.save(first, "one", live);
            live.add(point.withScope("one", "New"));
            var expected = List.copyOf(live);
            queue.save(first, "one", live);
            live.clear();
            require(queue.latest(first).waypoints().equals(expected));
            release.countDown();
            require(firstWrite.join() && writes.equals(List.of(List.of(point), expected)));
            require(!queue.save(second, "two", List.of(point)).join());
            require(queue.latest(first) == null && queue.latest(second).serverKey().equals("two"));
            fail.set(false);
            require(queue.flush() && queue.latest(second) == null);
        } finally {
            release.countDown();
            queue.close();
        }
    }

    private static void await(CountDownLatch latch) {
        try {
            require(latch.await(10, TimeUnit.SECONDS));
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new AssertionError(interrupted);
        }
    }

    private static void require(boolean condition) {
        if (!condition) throw new AssertionError("Waypoint persistence regression");
    }
}
