package pl.slogerski.waypointsplus.fabric;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;

final class SchemaFallbackCheck {
    private static final String FOLDER = "abcdefghijklmnop";
    private static final String PROFILES = """
            {"test":{"schemaVersion":2,"names":["Default"],"activeIndex":0,"folder":"abcdefghijklmnop"}}
            """;
    private static final String FUTURE = """
            {"waypoints":[{"unknown":true}],"schemaVersion":3}
            """;

    private SchemaFallbackCheck() { }

    static void run(String json) throws IOException {
        Path root = Files.createTempDirectory("waypointsplus-schemas-");
        try {
            checkCancel(root.resolve("cancel"));
            checkRestore(root.resolve("restore"), json);
            checkDefaults(root.resolve("defaults"));
            checkProfiles(root.resolve("profiles"), json);
            checkGlobalFiles(root.resolve("global"));
            checkRollback(root.resolve("rollback"), json);
        } finally {
            try (var files = Files.walk(root)) {
                for (Path path : files.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(path);
            }
        }
    }

    private static Path setup(Path directory) throws IOException {
        Path folder = Files.createDirectories(directory.resolve("waypoints").resolve(FOLDER));
        Files.writeString(directory.resolve("profiles.json"), PROFILES);
        return Files.writeString(folder.resolve("waypoints.json"), FUTURE);
    }

    private static WaypointConfigStore open(Path directory) {
        var store = new WaypointConfigStore(directory, false);
        store.load();
        store.ensureServerLoaded("test");
        return store;
    }

    private static void checkCancel(Path directory) throws IOException {
        Path file = setup(directory);
        var store = open(directory);
        try {
            require(store.backups.pollUpdate() == null);
            var warning = store.backups.poll();
            require(warning.needsUpdate() && warning.newer().found() == 3 && warning.newer().supported() == 2);
            require(store.addWaypoint("blocked", "test", "minecraft:overworld", 1, 2, 3,
                    "FFC72424", "default", "") == null);
            store.load();
            require(store.backups.poll().needsUpdate());
            require(store.backups.mute(warning));
        } finally {
            store.close();
        }
        store = open(directory);
        try {
            require(!store.backups.hasPending());
            require(Files.readString(file).equals(FUTURE) && !DataBackups.hasBackup(file));
            require(Files.notExists(file.resolveSibling("recovery")));
            Files.writeString(file, FUTURE.replace("3", "4"));
            store.load();
            require(store.backups.poll().newer().found() == 4);
            Files.writeString(file, "{");
            store.load();
            require(!store.backups.poll().needsUpdate());
        } finally {
            store.close();
        }
    }

    private static void checkRestore(Path directory, String json) throws IOException {
        Path file = setup(directory);
        DataBackups.checkpoint(file, json.getBytes(StandardCharsets.UTF_8), bytes -> BackupValidation.waypoints(bytes, "test"), true);
        DataBackups.checkpoint(file, FUTURE.getBytes(StandardCharsets.UTF_8), bytes -> 1, true);
        var store = open(directory);
        try {
            var warning = store.backups.poll();
            require(warning.needsUpdate() && warning.copies().size() == 1);
            require(!store.restore(warning, warning.copies().get(0)));
            Files.writeString(file, FUTURE + " ");
            require(!store.downgrade(warning) && Files.readString(file).equals(FUTURE + " "));
            Files.writeString(file, FUTURE);
            require(store.downgrade(warning));
            require(store.waypoints("test").size() == 1 && Files.readString(file).equals(json));
            Path archive = archive(file);
            require(Files.readString(archive.resolve("waypoints.json")).equals(FUTURE));
            require(Files.readString(archive.resolve("waypoints.json.backup")).equals(FUTURE));
            require(Files.readString(archive.resolve("waypoints.json.backup.old")).equals(json));
            require(Files.readString(file.resolveSibling("waypoints.json.backup")).equals(json));
        } finally {
            store.close();
        }
    }

    private static void checkDefaults(Path directory) throws IOException {
        Path file = setup(directory);
        var store = open(directory);
        try {
            var warning = store.backups.poll();
            require(warning.copies().isEmpty() && store.downgrade(warning));
            require(Files.readString(archive(file).resolve("waypoints.json")).equals(FUTURE));
            require(BackupValidation.waypoints(Files.readAllBytes(file), "test") == 0);
            require(store.addWaypoint("new", "test", "minecraft:overworld", 1, 2, 3,
                    "FFC72424", "default", "") != null);
            store.load();
            require(store.waypoints("test").size() == 1 && !store.backups.hasPending());
        } finally {
            store.close();
        }
    }

    private static void checkProfiles(Path directory, String json) throws IOException {
        Path file = setup(directory);
        Files.writeString(file, json);
        Path profiles = directory.resolve("profiles.json");
        String newer = PROFILES.replace("Version\":2", "Version\":3");
        Files.writeString(profiles, newer);
        var store = open(directory);
        try {
            var warning = store.backups.pollUpdate();
            require(warning.file().equals(profiles) && warning.needsUpdate());
            require(store.waypoints("test").isEmpty() && Files.readString(profiles).equals(newer));
            require(store.downgrade(warning));
            require(Files.readString(archive(profiles).resolve("profiles.json")).equals(newer));
            require(Files.readString(file).equals(json));
            require(BackupValidation.readProfiles(Files.readAllBytes(profiles)).getAsJsonObject("test")
                    .get("folder").getAsString().equals(FOLDER));
            require(store.waypoints("test").size() == 1);
        } finally {
            store.close();
        }
    }

    private static void checkGlobalFiles(Path directory) throws IOException {
        Files.createDirectories(directory);
        for (String name : List.of("settings.json", "waypoints.json", "language.json")) {
            Path file = Files.writeString(directory.resolve(name), FUTURE);
            var store = new WaypointConfigStore(directory, false);
            try {
                store.load();
                var warning = store.backups.pollUpdate();
                require(warning.file().equals(file) && warning.newer().supported() == 1);
                require(store.downgrade(warning));
                require(Files.readString(archive(file).resolve(name)).equals(FUTURE));
                require(!store.backups.hasPending());
            } finally {
                store.close();
            }
        }
        Path presets = directory.resolve("presets.json");
        require(SchemaVersion.newer(presets, null, FUTURE.getBytes(StandardCharsets.UTF_8)).supported() == 2);
    }

    private static void checkRollback(Path directory, String json) throws IOException {
        Path file = setup(directory);
        DataBackups.checkpoint(file, json.getBytes(StandardCharsets.UTF_8), bytes -> 1, true);
        Path copy = file.resolveSibling("waypoints.json.backup");
        var store = open(directory);
        try {
            var warning = store.backups.poll();
            Files.writeString(copy, "changed");
            require(!store.downgrade(warning) && Files.readString(file).equals(FUTURE));
            Files.writeString(copy, json);
            Files.createDirectory(file.resolveSibling("waypoints.json.backup.old"));
            require(!store.downgrade(warning));
            require(Files.readString(file).equals(FUTURE) && Files.readString(copy).equals(json));
        } finally {
            store.close();
        }
    }

    private static Path archive(Path file) throws IOException {
        try (var children = Files.list(file.resolveSibling("recovery"))) {
            return children.filter(path -> path.getFileName().toString().startsWith(file.getFileName() + ".v"))
                    .findFirst().orElseThrow();
        }
    }

    private static void require(boolean valid) {
        if (!valid) throw new AssertionError("Schema fallback regression");
    }
}
