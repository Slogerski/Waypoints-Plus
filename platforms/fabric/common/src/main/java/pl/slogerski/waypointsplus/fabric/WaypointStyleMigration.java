package pl.slogerski.waypointsplus.fabric;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import pl.slogerski.waypointsplus.core.Waypoint;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

final class WaypointStyleMigration {
    static final int PRESET_SCHEMA = 2;
    static final int WAYPOINT_SCHEMA = 2;
    static final int MAX_PRESET_BYTES = 4 * 1024 * 1024;
    private static final int MAX_ASSIGNMENTS = 32000;

    private WaypointStyleMigration() { }

    static int schema(JsonObject root, int supported) throws IOException {
        JsonElement value = root.get("schemaVersion");
        if (value == null) return 0;
        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()) throw new IOException("Invalid data schema");
        int version;
        try {
            version = value.getAsBigDecimal().intValueExact();
        } catch (ArithmeticException | NumberFormatException exception) {
            throw new IOException("Invalid data schema", exception);
        }
        if (version < 0 || version > supported) throw new IOException("Unsupported data schema: " + version);
        return version;
    }

    static void apply(Path presetsFile, List<Waypoint> waypoints) throws IOException {
        if (waypoints.isEmpty()) return;
        PresetFile source = Files.notExists(presetsFile) ? null : read(presetsFile);
        if (source == null || source.schema() == PRESET_SCHEMA) {
            Path backup = backupOf(presetsFile);
            if (Files.notExists(backup)) return;
            source = read(backup);
            if (source.schema() == PRESET_SCHEMA) throw new IOException("Invalid preset backup schema");
        }
        var assignments = readIds(source.root(), "assignments");
        var icons = readIds(source.root(), "items");
        for (int i = 0; i < waypoints.size(); i++) {
            Waypoint waypoint = waypoints.get(i);
            String preset = assignments.get(waypoint.id());
            if (preset != null && "default".equals(waypoint.presetId())) {
                waypoints.set(i, waypoint.withStyle(preset, icons.get(waypoint.id())));
            }
        }
    }

    private static Map<UUID, String> readIds(JsonObject root, String key) throws IOException {
        JsonElement value = root.get(key);
        if (value == null || value.isJsonNull()) return Map.of();
        if (!value.isJsonObject() || value.getAsJsonObject().size() > MAX_ASSIGNMENTS) {
            throw new IOException("Invalid legacy " + key);
        }
        Map<UUID, String> result = new HashMap<>();
        for (var entry : value.getAsJsonObject().entrySet()) {
            JsonElement id = entry.getValue();
            if (id.isJsonNull()) continue;
            if (!id.isJsonPrimitive() || !id.getAsJsonPrimitive().isString()) {
                throw new IOException("Invalid legacy " + key + " entry");
            }
            try {
                result.put(UUID.fromString(entry.getKey()), id.getAsString());
            } catch (IllegalArgumentException exception) {
                throw new IOException("Invalid legacy waypoint ID", exception);
            }
        }
        return result;
    }

    static PresetFile read(Path file) throws IOException {
        byte[] bytes = readBytes(file);
        String json = new String(bytes, StandardCharsets.UTF_8);
        if (!shallowJson(json)) throw new IOException("Invalid preset JSON depth");
        try {
            JsonObject root = JsonParser.parseString(json).getAsJsonObject();
            return new PresetFile(bytes, root, schema(root, PRESET_SCHEMA));
        } catch (RuntimeException exception) {
            throw new IOException("Invalid preset JSON", exception);
        }
    }

    static void preserve(Path file, PresetFile legacy) throws IOException {
        if (legacy.schema() == PRESET_SCHEMA) throw new IOException("Expected legacy presets");
        if (!Arrays.equals(legacy.bytes(), readBytes(file))) throw new IOException("Legacy presets changed during migration");
        Path backup = backupOf(file);
        if (!Files.notExists(backup)) {
            if (!Arrays.equals(legacy.bytes(), readBytes(backup))) throw new IOException("Legacy preset backup already differs");
            return;
        }
        Path temporary = Files.createTempFile(file.getParent(), "presets-v1-", ".tmp");
        try {
            Files.write(temporary, legacy.bytes());
            try {
                Files.move(temporary, backup);
            } catch (FileAlreadyExistsException exception) {
                if (!Arrays.equals(legacy.bytes(), readBytes(backup))) throw exception;
            }
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    private static Path backupOf(Path file) {
        return file.resolveSibling("presets-v1.json");
    }

    private static byte[] readBytes(Path file) throws IOException {
        try (var stream = Files.newInputStream(file)) {
            byte[] bytes = stream.readNBytes(MAX_PRESET_BYTES + 1);
            if (bytes.length > MAX_PRESET_BYTES) throw new IOException("Preset file is too large");
            return bytes;
        }
    }

    static boolean shallowJson(String json) {
        int depth = 0;
        boolean quoted = false;
        boolean escaped = false;
        for (int i = 0; i < json.length(); i++) {
            char character = json.charAt(i);
            if (quoted) {
                if (escaped) escaped = false;
                else if (character == '\\') escaped = true;
                else if (character == '"') quoted = false;
            } else if (character == '"') quoted = true;
            else if (character == '{' || character == '[') { if (++depth > 12) return false; }
            else if (character == '}' || character == ']') { if (--depth < 0) return false; }
        }
        return depth == 0 && !quoted;
    }

    record PresetFile(byte[] bytes, JsonObject root, int schema) { }
}
