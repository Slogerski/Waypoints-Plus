package pl.slogerski.waypointsplus.fabric;

import com.google.gson.JsonObject;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;

final class WaypointFolders {
    static final int SCHEMA = 2;
    static final String FILE = "waypoints.json";
    private static final Pattern ID = Pattern.compile("[a-z0-9]{16}");

    private WaypointFolders() { }

    static boolean isId(String value) {
        return value != null && ID.matcher(value).matches();
    }

    static boolean isLegacyFile(String name) {
        return name != null && name.length() == 21 && name.endsWith(".json") && isId(id(name));
    }

    static String id(String file) {
        return file.substring(0, 16);
    }

    static Path file(Path directory, String folder) throws IOException {
        if (!isId(folder)) throw new IOException("Invalid waypoint folder");
        Path path = directory.resolve(folder);
        if (!Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS)) throw new IOException("Unavailable waypoint folder: " + path);
        return path.resolve(FILE);
    }

    static boolean needsMigration(JsonObject profiles) {
        for (var entry : profiles.entrySet()) {
            JsonObject state = entry.getValue().getAsJsonObject();
            if (!state.has("schemaVersion") || state.get("schemaVersion").getAsInt() < SCHEMA) return true;
        }
        return false;
    }

    static List<Copy> prepare(Path directory, JsonObject profiles) throws IOException {
        List<Copy> copies = new ArrayList<>();
        for (var entry : profiles.entrySet()) {
            JsonObject state = entry.getValue().getAsJsonObject();
            if (state.has("file")) {
                String name = state.get("file").getAsString();
                if (!isLegacyFile(name)) throw new IOException("Invalid waypoint file");
                String folder = id(name);
                try {
                    Path original = directory.resolve(name);
                    if (Files.notExists(original, LinkOption.NOFOLLOW_LINKS)) {
                        Path current = file(directory, folder);
                        if (!Files.isRegularFile(current, LinkOption.NOFOLLOW_LINKS) && !DataBackups.hasBackup(current)) {
                            throw new IOException("Missing waypoint data for " + folder);
                        }
                    } else {
                        copies.add(prepareFile(original, directory.resolve(folder), entry.getKey()));
                    }
                } catch (IOException | RuntimeException error) {
                    if (!state.has("schemaVersion")) state.addProperty("schemaVersion", 1);
                    LoggerFactory.getLogger("Waypoints Plus").warn("Cannot migrate {}; keeping the original link", name, error);
                    continue;
                }
                state.remove("file");
                state.addProperty("folder", folder);
            }
            state.addProperty("schemaVersion", SCHEMA);
        }
        return copies;
    }

    private static Copy prepareFile(Path original, Path folder, String server) throws IOException {
        byte[] bytes = DataBackups.read(original);
        BackupValidation.waypoints(bytes, server.startsWith("singleplayer:") ? null : server);
        if (Files.notExists(folder, LinkOption.NOFOLLOW_LINKS)) Files.createDirectory(folder);
        Path target = file(folder.getParent(), folder.getFileName().toString());
        if (Files.notExists(target, LinkOption.NOFOLLOW_LINKS)) {
            if (DataBackups.hasBackup(target)) throw new IOException("Unresolved backups in " + folder);
            Path temporary = folder.resolve(FILE + "." + UUID.randomUUID() + ".tmp");
            try {
                DataBackups.writeNew(temporary, bytes);
                Files.move(temporary, target);
            } finally {
                Files.deleteIfExists(temporary);
            }
        }
        Copy copy = new Copy(original, target);
        copy.verify();
        return copy;
    }

    record Copy(Path source, Path target) {
        void verify() throws IOException {
            if (!Files.isDirectory(target.getParent(), LinkOption.NOFOLLOW_LINKS)
                    || !Files.isRegularFile(source, LinkOption.NOFOLLOW_LINKS)
                    || !Files.isRegularFile(target, LinkOption.NOFOLLOW_LINKS)
                    || Files.mismatch(source, target) != -1) {
                throw new IOException("Conflicting waypoint data: " + source);
            }
        }
    }

    static void commit(Path profiles, byte[] original, byte[] updated, List<Copy> copies) throws IOException {
        BackupValidation.profiles(updated);
        for (Copy copy : copies) copy.verify();
        if (!Arrays.equals(original, DataBackups.read(profiles))) throw new IOException("Profiles changed during migration");
        DataBackups.replace(profiles, updated);
        if (!Arrays.equals(updated, DataBackups.read(profiles))) throw new IOException("Could not verify migrated profiles");
        for (Copy copy : copies) {
            try {
                copy.verify();
                Files.delete(copy.source());
            } catch (IOException | RuntimeException error) {
                LoggerFactory.getLogger("Waypoints Plus").warn("Keeping legacy file {}", copy.source(), error);
            }
        }
    }
}
