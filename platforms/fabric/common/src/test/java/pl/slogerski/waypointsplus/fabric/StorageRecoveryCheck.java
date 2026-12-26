package pl.slogerski.waypointsplus.fabric;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

public final class StorageRecoveryCheck {
    private static final String SERVER = "test";
    private static final String FUTURE = "{\"schemaVersion\":99,\"waypoints\":[]}";
    private static final String EMPTY = "{\"schemaVersion\":2,\"waypoints\":[]}";
    private final Path root;
    private WaypointConfigStore store;
    private Path file;
    private Path latest;
    private Path old;
    private Path index;

    private StorageRecoveryCheck(Path root) {
        this.root = root;
    }

    private static void require(boolean valid) {
        if (!valid) throw new AssertionError("Storage recovery failed");
    }

    private Path file(String server) throws IOException {
        var state = BackupValidation.readProfiles(Files.readAllBytes(root.resolve("profiles.json")));
        String id = state.getAsJsonObject(server).get("folder").getAsString();
        return root.resolve("waypoints").resolve(id).resolve("waypoints.json");
    }

    private static int count(Path path) throws IOException {
        return BackupValidation.waypoints(Files.readAllBytes(path), null);
    }

    private static void add(WaypointConfigStore target, String server, String name) {
        require(target.addWaypoint(name, server, "minecraft:overworld", 1, 2, 3,
                "FFC72424", "default", "") != null);
    }

    private void save(String name) {
        add(store, SERVER, name);
        require(store.flushPendingData());
    }

    private void start() throws IOException {
        store = new WaypointConfigStore(root, false);
        store.load();
        store.ensureServerLoaded(SERVER);
        save("One");
        save("Two");
        file = file(SERVER);
        latest = file.resolveSibling("waypoints.json.backup");
        old = file.resolveSibling("waypoints.json.backup.old");
        index = file.resolveSibling("waypoints.json.backup.sha256");
        require(count(file) == 2 && count(latest) == 2 && count(old) == 1);
    }

    private void restore(Path path, int choice) throws IOException {
        Files.writeString(path, "{");
        store.load();
        var problem = store.backups.poll();
        require(problem.file().equals(path));
        require(store.restore(problem, problem.copies().get(choice)));
    }

    private void check(String test) throws IOException {
        Path profiles = root.resolve("profiles.json");
        switch (test) {
            case "damaged-copies-on-load" -> {
                Files.writeString(latest, "{");
                Files.writeString(old, "{");
                store.load();
                require(store.waypoints(SERVER).size() == 2 && Files.mismatch(file, latest) == -1);
                restore(file, 0);
                require(store.waypoints(SERVER).size() == 2);
            }
            case "interrupted-backup" -> {
                byte[] second = Files.readAllBytes(file);
                Files.writeString(file, Files.readString(file).replace("Two", "Renamed"));
                store.load();
                require(Files.mismatch(file, latest) == -1 && Arrays.equals(second, Files.readAllBytes(old)));
                save("Three");
                require(Files.readString(old).contains("Renamed") && count(latest) == 3);
            }
            case "locked-indexes" -> {
                Path spare = index.resolveSibling(index.getFileName() + ".old");
                byte[] last = Files.readAllBytes(latest), previous = Files.readAllBytes(old);
                try (var a = java.nio.channels.FileChannel.open(index, java.nio.file.StandardOpenOption.WRITE);
                     var b = java.nio.channels.FileChannel.open(spare, java.nio.file.StandardOpenOption.WRITE);
                     var first = a.lock(); var second = b.lock()) {
                    require(first.isValid() && second.isValid());
                    boolean locked;
                    try {
                        Files.readAllBytes(index);
                        locked = false;
                    } catch (IOException expected) {
                        locked = true;
                    }
                    if (locked) {
                        add(store, SERVER, "Three");
                        require(!store.flushPendingData() && count(file) == 3);
                        require(store.backups.poll().issue() == DataBackups.Issue.BACKUP);
                        require(Arrays.equals(last, Files.readAllBytes(latest)));
                        require(Arrays.equals(previous, Files.readAllBytes(old)));
                        try (var files = Files.list(file.getParent())) {
                            require(files.noneMatch(path -> path.getFileName().toString().contains(".corrupted-")));
                        }
                    }
                }
                require(store.flushPendingData() && Files.mismatch(file, latest) == -1 && count(old) == count(file) - 1);
            }
            case "backup-only-retry", "changed-before-retry" -> {
                byte[] last = Files.readAllBytes(latest), previous = Files.readAllBytes(old);
                Path held = Files.move(index, root.resolve("held-index"));
                Files.createDirectory(index);
                add(store, SERVER, "Three");
                require(!store.flushPendingData() && count(file) == 3);
                require(store.backups.poll().issue() == DataBackups.Issue.BACKUP);
                require(Arrays.equals(last, Files.readAllBytes(latest)) && Arrays.equals(previous, Files.readAllBytes(old)));
                Files.delete(index);
                Files.move(held, index);
                if (test.equals("changed-before-retry")) {
                    Files.writeString(file, FUTURE);
                    require(!store.flushPendingData() && Files.readString(file).equals(FUTURE));
                    require(Arrays.equals(last, Files.readAllBytes(latest)) && Arrays.equals(previous, Files.readAllBytes(old)));
                } else {
                    var stamp = Files.setLastModifiedTime(file, java.nio.file.attribute.FileTime.fromMillis(1234567800000L));
                    var before = Files.getLastModifiedTime(stamp);
                    require(store.flushPendingData() && Files.mismatch(file, latest) == -1 && count(old) == 2);
                    require(before.equals(Files.getLastModifiedTime(file)));
                }
            }
            case "invalid-legacy-preset" -> {
                var id = store.waypoints(SERVER).get(0).id();
                String legacy = "{\"schemaVersion\":1,\"presets\":[],\"assignments\":{\"" + id + "\":\"" + "a".repeat(36) + "\"}}";
                Path assignments = Files.writeString(root.resolve("presets-v1.json"), legacy);
                Files.writeString(file, Files.readString(file).replace("\"schemaVersion\": 2", "\"schemaVersion\": 1"));
                require(Files.readString(file).contains("\"schemaVersion\": 1"));
                store.load();
                require("default".equals(store.waypoints(SERVER).get(0).presetId()));
                save("Three");
                store.load();
                require(store.waypoints(SERVER).size() == 3 && count(file) == 3 && count(latest) == 3);
                require(Files.readString(assignments).equals(legacy));
            }
            case "damaged-old", "damaged-index" -> {
                Files.writeString(test.equals("damaged-old") ? old : index, "{");
                save("Three");
                store.load();
                save("Four");
                require(count(file) == 4 && count(latest) == 4 && count(old) == 3);
                require(!store.backups.hasPending());
                restore(file, 0);
                save("Five");
                require(count(file) == 5 && count(latest) == 5);
            }
            case "newer-during-play" -> {
                Files.writeString(file, FUTURE);
                byte[] original = Files.readAllBytes(latest);
                add(store, SERVER, "Three");
                require(!store.flushPendingData());
                require(Files.readString(file).equals(FUTURE) && Arrays.equals(original, Files.readAllBytes(latest)));
                require(store.backups.poll().issue() == DataBackups.Issue.CONFLICT);
                require(count(conflict()) == 3);
                store.load();
                require(store.backups.poll().needsUpdate());
            }
            case "missing-server" -> {
                add(store, "second", "Other");
                require(store.flushPendingData());
                Path second = file("second");
                restore(profiles, 1);
                require(file("second").equals(second) && store.waypoints("second").size() == 1);
            }
            case "missing-folder" -> {
                Files.move(file.getParent(), root.resolve("unavailable"));
                store.load();
                require(store.backups.poll().issue() == DataBackups.Issue.FOLDER);
                require(store.addWaypoint("new", SERVER, "minecraft:overworld", 1, 2, 3, "FFC72424", "default", "") == null);
            }
            case "interrupted-empty" -> {
                byte[] original = Files.readAllBytes(file);
                Files.writeString(file, EMPTY);
                store.load();
                require(store.backups.poll().copies().size() == 2);
                Files.write(file, original);
                store.load();
                DataBackups.beforeEmpty(file, EMPTY.getBytes(java.nio.charset.StandardCharsets.UTF_8),
                        data -> BackupValidation.waypoints(data, SERVER));
                Files.writeString(file, EMPTY);
                store.load();
                require(!store.backups.hasPending() && store.waypoints(SERVER).isEmpty());
                require(count(latest) == 2 && count(old) == 1);
            }
            case "late-copy" -> {
                byte[] original = Files.readAllBytes(file);
                Files.writeString(file, FUTURE);
                Files.move(latest, root.resolve("saved-latest"));
                Files.move(old, root.resolve("saved-old"));
                store.load();
                var problem = store.backups.poll();
                require(problem.copies().isEmpty());
                DataBackups.checkpoint(file, original, b -> BackupValidation.waypoints(b, SERVER), true);
                require(!store.downgrade(problem) && Files.readString(file).equals(FUTURE) && count(latest) == 2);
                store.load();
                require(store.downgrade(store.backups.poll()) && count(file) == 2);
            }
            case "two-stores" -> {
                var other = new WaypointConfigStore(root, false);
                try {
                    other.load();
                    other.ensureServerLoaded(SERVER);
                    save("Third-A");
                    add(other, SERVER, "Third-B");
                    require(!other.flushPendingData());
                    require(Files.readString(file).contains("Third-A") && Files.readString(latest).contains("Third-A"));
                    require(Files.readString(conflict()).contains("Third-B"));
                    other.load();
                    require(other.waypoints(SERVER).size() == 3 && other.flushPendingData());
                } finally {
                    other.close();
                }
            }
            case "renamed", "missing-profile" -> {
                store.addProfile(SERVER, "Bases");
                save("Spawn");
                if (test.equals("renamed")) {
                    store.renameProfile(SERVER, "Bases", "Houses");
                    restore(file, 1);
                } else restore(profiles, 1);
                require(store.waypoints(SERVER).size() == 3 && store.profiles(SERVER).contains("Bases"));
                store.load();
                require(store.profiles(SERVER).contains("Bases"));
            }
            case "language" -> {
                Path lang = root.resolve("language.json");
                store.close();
                byte[] original = Files.readAllBytes(lang);
                store = new WaypointConfigStore(root, false);
                restore(lang, 0);
                require(Arrays.equals(original, Files.readAllBytes(lang)));
            }
            case "missing-primary" -> {
                Files.move(file, root.resolve("absent"));
                store.load();
                var problem = store.backups.poll();
                require(problem.copies().size() == 2 && store.restore(problem, problem.copies().get(0)));
                require(store.waypoints(SERVER).size() == 2);
            }
            case "both-indexes" -> {
                byte[] original = Files.readAllBytes(latest);
                Files.writeString(index, "{");
                Files.writeString(index.resolveSibling(index.getFileName() + ".old"), "{");
                save("Three");
                require(count(latest) == 3 && count(file) == 3);
                try (var files = Files.list(file.getParent())) {
                    var archived = files.filter(p -> p.getFileName().toString().startsWith("waypoints.json.backup.corrupted-"))
                            .findFirst().orElseThrow();
                    require(Arrays.equals(original, Files.readAllBytes(archived)));
                }
            }
            case "blocked-write" -> {
                byte[] original = Files.readAllBytes(file);
                try (var channel = java.nio.channels.FileChannel.open(root.resolve(".write.lock"),
                        java.nio.file.StandardOpenOption.WRITE); var lock = channel.lock()) {
                    require(lock.isValid());
                    add(store, SERVER, "Three");
                    require(!store.flushPendingData());
                    require(Arrays.equals(original, Files.readAllBytes(file)) && count(latest) == 2 && count(old) == 1);
                    require(store.backups.poll().issue() == DataBackups.Issue.WRITE);
                }
                require(store.flushPendingData() && count(file) == 3 && count(latest) == 3);
            }
            case "profile-conflict" -> {
                store.addProfile(SERVER, "Bases");
                save("Spawn");
                byte[] original = Files.readAllBytes(file);
                Files.writeString(profiles, Files.readString(profiles) + " ");
                store.removeProfile(SERVER, "Bases");
                require(!store.flushPendingData());
                require(store.backups.poll().issue() == DataBackups.Issue.CONFLICT);
                require(Arrays.equals(original, Files.readAllBytes(file)) && count(latest) == 3);
                store.load();
                require(store.profiles(SERVER).contains("Bases") && store.waypoints(SERVER).size() == 3);
                store.removeProfile(SERVER, "Bases");
                require(store.flushPendingData() && count(file) == 2 && count(old) == 3);
            }
            case "ambiguous" -> {
                Path other = Files.createDirectory(file.getParent().resolveSibling("0123456789abcdef"));
                Files.copy(file, other.resolve("waypoints.json"));
                store.close();
                Files.move(profiles, root.resolve("missing"));
                Files.move(root.resolve("profiles.json.backup"), root.resolve("missing-backup"));
                store = new WaypointConfigStore(root, false);
                store.load();
                require(store.waypoints(SERVER).isEmpty());
                require(store.backups.poll().issue() == DataBackups.Issue.AMBIGUOUS);
                require(count(file) == 2 && count(other.resolve("waypoints.json")) == 2);
            }
            default -> throw new AssertionError(test);
        }
    }

    private Path conflict() throws IOException {
        try (var files = Files.list(file.resolveSibling("recovery"))) {
            return files.filter(p -> p.getFileName().toString().contains(".conflict-")).findFirst().orElseThrow();
        }
    }

    public static void main(String[] args) throws IOException {
        for (String test : List.of("damaged-old", "damaged-index", "newer-during-play", "missing-server",
                "missing-folder", "interrupted-empty", "late-copy", "two-stores", "renamed", "missing-profile",
                "language", "missing-primary", "both-indexes", "blocked-write", "profile-conflict", "ambiguous",
                "damaged-copies-on-load", "interrupted-backup", "locked-indexes", "backup-only-retry",
                "changed-before-retry", "invalid-legacy-preset")) {
            Path root = Files.createTempDirectory("waypointsplus-recovery-");
            var check = new StorageRecoveryCheck(root);
            try {
                check.start();
                check.check(test);
            } catch (Exception | AssertionError error) {
                throw new AssertionError(test, error);
            } finally {
                if (check.store != null) check.store.close();
                try (var files = Files.walk(root)) {
                    for (Path path : files.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(path);
                }
            }
        }
    }
}
