package pl.slogerski.waypointsplus.fabric;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

final class WaypointProfileRecovery {
    private WaypointProfileRecovery() { }

    static Set<String> restoreMissingFileLinks(Path directory, JsonObject profiles) throws IOException {
        Set<String> assigned = new HashSet<>();
        for (var entry : profiles.entrySet()) {
            String id = folder(entry.getValue().getAsJsonObject());
            if (isUsable(id, directory)) assigned.add(id);
        }
        Map<String, String> candidates = new HashMap<>();
        Set<String> ambiguous = new HashSet<>();
        try (var files = Files.list(directory)) {
            files.forEach(file -> inspect(file, assigned, candidates, ambiguous));
        }
        for (var entry : candidates.entrySet()) {
            String server = entry.getKey();
            JsonObject profile = profiles.getAsJsonObject(server);
            if (profile != null && assigned.contains(folder(profile))) {
                ambiguous.remove(server);
                continue;
            }
            if (ambiguous.contains(server)) continue;
            if (profile == null) {
                profile = new JsonObject();
                JsonArray names = new JsonArray();
                names.add("Default");
                profile.add("names", names);
                profiles.add(server, profile);
            }
            String name = entry.getValue();
            boolean legacy = WaypointFolders.isLegacyFile(name);
            profile.remove("folder");
            profile.remove("file");
            profile.addProperty(legacy ? "file" : "folder", name);
            profile.addProperty("schemaVersion", legacy ? 1 : WaypointFolders.SCHEMA);
        }
        return ambiguous;
    }

    private static void inspect(Path file, Set<String> assigned, Map<String, String> candidates, Set<String> ambiguous) {
        String fileName = file.getFileName().toString();
        try {
            if (WaypointFolders.isId(fileName)) {
                if (assigned.contains(fileName)) return;
                file = WaypointFolders.file(file.getParent(), fileName);
            } else if (!WaypointFolders.isLegacyFile(fileName) || assigned.contains(WaypointFolders.id(fileName))) {
                return;
            }
            byte[] data = DataBackups.read(file);
            JsonElement root = BackupValidation.parse(data);
            JsonArray waypoints;
            if (root.isJsonArray()) {
                waypoints = root.getAsJsonArray();
            } else if (root.isJsonObject() && root.getAsJsonObject().has("waypoints")
                    && root.getAsJsonObject().get("waypoints").isJsonArray()) {
                waypoints = root.getAsJsonObject().getAsJsonArray("waypoints");
            } else {
                return;
            }

            String serverKey = null;
            int count = 0;
            for (JsonElement element : waypoints) {
                if (!element.isJsonObject()) continue;
                String waypointServer = stringValue(element.getAsJsonObject().get("serverKey"));
                if (waypointServer == null || waypointServer.isBlank()) continue;
                if (serverKey != null && !serverKey.equals(waypointServer)) return;
                serverKey = waypointServer;
                count++;
            }
            if (serverKey == null || count == 0) return;
            BackupValidation.waypoints(data, serverKey);

            String previous = candidates.putIfAbsent(serverKey, fileName);
            if (previous != null && !previous.equals(fileName)) ambiguous.add(serverKey);
        } catch (IOException | RuntimeException ignored) {
        }
    }

    private static String folder(JsonObject profile) {
        String old = stringValue(profile.get("file"));
        return old == null ? stringValue(profile.get("folder")) : WaypointFolders.id(old);
    }

    private static boolean isUsable(String folder, Path directory) {
        if (folder == null) return false;
        Path legacy = directory.resolve(folder + ".json");
        return Files.exists(directory.resolve(folder), LinkOption.NOFOLLOW_LINKS)
                || Files.exists(legacy, LinkOption.NOFOLLOW_LINKS) || DataBackups.hasBackup(legacy);
    }

    private static String stringValue(JsonElement element) {
        try {
            return element == null || element.isJsonNull() ? null : element.getAsString();
        } catch (RuntimeException ignored) {
            return null;
        }
    }
}
