package pl.slogerski.waypointsplus.fabric;

import com.google.gson.JsonObject;
import pl.slogerski.waypointsplus.core.Waypoint;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;

final class WaypointFoldersCheck {
    private static final String ID = "uw5192l9gqofohit";
    private static final String LEGACY = """
            {"test":{"schemaVersion":1,"names":["Default","Base"],"activeIndex":1,"file":"uw5192l9gqofohit.json"}}
            """;

    private WaypointFoldersCheck() { }

    static void run(String json, Waypoint point) throws IOException {
        Path root = Files.createTempDirectory("waypointsplus-folders-");
        try {
            checkUpgrade(root.resolve("upgrade"), json, point);
            checkInterrupted(root.resolve("interrupted"), json, point);
            checkConflict(root.resolve("conflict"), json, point);
            checkInvalidProfiles();
        } finally {
            try (var files = Files.walk(root)) {
                for (Path path : files.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(path);
            }
        }
    }

    private static Path setup(Path root, String json) throws IOException {
        Path directory = Files.createDirectories(root.resolve("waypoints"));
        Files.writeString(root.resolve("profiles.json"), LEGACY);
        Files.writeString(directory.resolve(ID + ".json"), json);
        return directory;
    }

    private static JsonObject state(Path root, String server) throws IOException {
        return BackupValidation.readProfiles(Files.readAllBytes(root.resolve("profiles.json"))).getAsJsonObject(server);
    }

    private static void checkUpgrade(Path root, String json, Waypoint point) throws IOException {
        Path dir = setup(root, json);
        Path previous = dir.resolve(ID + ".json");
        Path current = dir.resolve(ID).resolve("waypoints.json");
        Path history = dir.resolve(ID + ".json.backup");
        var store = new WaypointConfigStore(root, false);
        try {
            store.load();
            require(store.flushPendingData());
            JsonObject profile = state(root, "test");
            require(profile.get("schemaVersion").getAsInt() == 2 && !profile.has("file"));
            require(ID.equals(profile.get("folder").getAsString()));
            require(Files.notExists(previous) && Files.readString(current).equals(json));
            require(store.activeProfile("test").equals("Base"));
            require(store.waypoints("test").equals(List.of(point)));
            require(Files.readString(current.resolveSibling("waypoints.json.backup")).equals(json));
            require(Files.exists(current.resolveSibling("waypoints.json.backup.sha256")));
            require(Files.notExists(history));
            require(Files.readString(root.resolve("profiles.json.backup.old")).equals(LEGACY));
            store.load();
            require(store.waypoints("test").equals(List.of(point)));
            Files.writeString(current, "{");
            store.load();
            var problem = store.backups.poll();
            require(problem != null && problem.file().equals(current));
            require(store.restore(problem, problem.copies().get(0)));
            require(store.waypoints("test").equals(List.of(point)));
            Files.writeString(root.resolve("profiles.json"), LEGACY);
            store.load();
            require(store.waypoints("test").equals(List.of(point)));
            require(state(root, "test").has("folder"));
            store.ensureServerLoaded("new");
            require(store.flushPendingData());
            String fresh = state(root, "new").get("folder").getAsString();
            require(WaypointFolders.isId(fresh) && !ID.equals(fresh));
            require(Files.isRegularFile(dir.resolve(fresh).resolve("waypoints.json")));
            require(store.addWaypoint("New", "new", "minecraft:overworld", 1, 2, 3,
                    "FFC72424", "default", "") != null);
            require(store.flushPendingData());
            store.load();
            require(store.waypoints("new").size() == 1 && store.waypoints("test").equals(List.of(point)));
        } finally {
            store.close();
        }
    }

    private static void checkInterrupted(Path root, String json, Waypoint point) throws IOException {
        Path dir = setup(root, json);
        byte[] original = LEGACY.getBytes(StandardCharsets.UTF_8);
        JsonObject profiles = BackupValidation.readProfiles(original);
        var copies = WaypointFolders.prepare(dir, profiles);
        require(copies.size() == 1 && Files.isRegularFile(dir.resolve(ID + ".json")));
        Path file = root.resolve("profiles.json");
        Files.writeString(file, LEGACY + " ");
        try {
            WaypointFolders.commit(file, original, profiles.toString().getBytes(StandardCharsets.UTF_8), copies);
            throw new AssertionError("Overwrote concurrent changes");
        } catch (IOException expected) {
            require(Files.readString(file).equals(LEGACY + " "));
            require(Files.readString(dir.resolve(ID + ".json")).equals(json));
        }
        var store = new WaypointConfigStore(root, false);
        try {
            store.load();
            require(store.waypoints("test").equals(List.of(point)) && Files.notExists(dir.resolve(ID + ".json")));
            JsonObject missing = BackupValidation.readProfiles(original);
            missing.getAsJsonObject("test").remove("file");
            WaypointProfileRecovery.restoreMissingFileLinks(dir, missing);
            require(missing.getAsJsonObject("test").get("folder").getAsString().equals(ID));
        } finally {
            store.close();
        }
    }

    private static void checkConflict(Path root, String json, Waypoint point) throws IOException {
        Path dir = setup(root, json);
        Path target = Files.createDirectory(dir.resolve(ID)).resolve("waypoints.json");
        Files.writeString(target, "different");
        Path oldCopy = dir.resolve(ID + ".json.backup");
        Files.writeString(oldCopy, "private backup");
        var store = new WaypointConfigStore(root, false);
        try {
            store.load();
            require(state(root, "test").has("file"));
            require(store.waypoints("test").equals(List.of(point)));
            require(store.addWaypoint("Blocked", "test", "minecraft:overworld", 1, 2, 3,
                    "FFC72424", "default", "") == null);
            require(Files.readString(target).equals("different") && Files.readString(dir.resolve(ID + ".json")).equals(json));
            Files.writeString(target, json);
            store.load();
            require(state(root, "test").has("folder") && Files.readString(oldCopy).equals("private backup"));
            require(Files.notExists(target.resolveSibling("waypoints.json.backup.old")));
        } finally {
            store.close();
        }
    }

    private static void checkInvalidProfiles() {
        for (String invalid : List.of(
                LEGACY.replace("Version\":1", "Version\":3"),
                LEGACY.replace("Version\":1", "Version\":2"),
                LEGACY.replace(ID, "../outside"),
                LEGACY.replace("\"file\"", "\"folder\":\"" + ID + "\",\"file\""),
                LEGACY.replace("}}", "},\"new\":{\"schemaVersion\":2,\"names\":[\"Default\"],\"folder\":\"" + ID + "\"}}"))) {
            try {
                BackupValidation.profiles(invalid.getBytes(StandardCharsets.UTF_8));
                throw new AssertionError("Accepted invalid profile: " + invalid);
            } catch (IOException expected) { }
        }
    }

    private static void require(boolean valid) {
        if (!valid) throw new AssertionError("Waypoint folder migration regression");
    }
}
