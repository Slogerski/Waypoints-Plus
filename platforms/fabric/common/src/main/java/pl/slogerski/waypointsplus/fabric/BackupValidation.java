package pl.slogerski.waypointsplus.fabric;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import pl.slogerski.waypointsplus.core.Waypoint;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

final class BackupValidation {
    private static final Gson GSON = new Gson();
    private static final Pattern COLOR = Pattern.compile("[0-9a-fA-F]{8}");
    private static final Pattern ICON = Pattern.compile("(?:[a-z0-9_.-]+:)?[a-z0-9_./-]+");

    private BackupValidation() { }

    private static void require(boolean valid) throws IOException {
        if (!valid) throw new IOException("Invalid Waypoints Plus data");
    }

    private static JsonReader reader(byte[] data) {
        return new JsonReader(new InputStreamReader(new ByteArrayInputStream(data), StandardCharsets.UTF_8.newDecoder()));
    }

    private static JsonElement value(JsonReader in, int depth) throws IOException {
        require(depth <= 12);
        switch (in.peek()) {
            case BEGIN_OBJECT -> {
                JsonObject result = new JsonObject();
                in.beginObject();
                while (in.hasNext()) {
                    String key = in.nextName();
                    require(!result.has(key));
                    result.add(key, value(in, depth + 1));
                }
                in.endObject();
                return result;
            }
            case BEGIN_ARRAY -> {
                JsonArray result = new JsonArray();
                in.beginArray();
                while (in.hasNext()) result.add(value(in, depth + 1));
                in.endArray();
                return result;
            }
            case STRING -> { return new JsonPrimitive(in.nextString()); }
            case BOOLEAN -> { return new JsonPrimitive(in.nextBoolean()); }
            case NUMBER -> {
                BigDecimal number = new BigDecimal(in.nextString());
                require(number.scale() >= -308 && number.scale() <= 324 && Double.isFinite(number.doubleValue()));
                return new JsonPrimitive(number);
            }
            case NULL -> { in.nextNull(); return JsonNull.INSTANCE; }
            default -> throw new IOException("Invalid JSON");
        }
    }

    static JsonElement parse(byte[] data) throws IOException {
        try (JsonReader in = reader(data)) {
            JsonElement root = value(in, 0);
            require(in.peek() == JsonToken.END_DOCUMENT);
            return root;
        }
    }

    private static String text(JsonElement field) throws IOException {
        require(field != null && field.isJsonPrimitive() && field.getAsJsonPrimitive().isString());
        return field.getAsString();
    }

    private static int integer(JsonElement field) throws IOException {
        require(field != null && field.isJsonPrimitive() && field.getAsJsonPrimitive().isNumber());
        return field.getAsBigDecimal().intValueExact();
    }

    static int settings(byte[] data) throws IOException {
        JsonObject root = parse(data).getAsJsonObject();
        WaypointStyleMigration.schema(root, SchemaVersion.SETTINGS);
        require(root.has("scale") && (root.has("enabled") || !root.has("schemaVersion")));
        WaypointSettings settings = GSON.fromJson(root, WaypointSettings.class);
        settings.sanitize();
        JsonObject normalized = parse(GSON.toJson(settings).getBytes(StandardCharsets.UTF_8)).getAsJsonObject();
        for (var entry : root.entrySet()) {
            if (normalized.has(entry.getKey())) require(entry.getValue().equals(normalized.get(entry.getKey())));
        }
        return -1;
    }

    static int profiles(byte[] data) throws IOException {
        return readProfiles(data).size();
    }

    static JsonObject readProfiles(byte[] data) throws IOException {
        JsonObject profiles = parse(data).getAsJsonObject();
        Set<String> folders = new HashSet<>();
        for (var entry : profiles.entrySet()) {
            require(!entry.getKey().isBlank());
            JsonObject state = entry.getValue().getAsJsonObject();
            int schema = WaypointStyleMigration.schema(state, WaypointFolders.SCHEMA);
            JsonArray names = state.getAsJsonArray("names");
            Set<String> seen = new HashSet<>();
            for (JsonElement name : names) require(!text(name).isBlank() && seen.add(text(name)));
            int active = state.has("activeIndex") ? integer(state.get("activeIndex")) : 0;
            require(active >= 0 && active < names.size());
            if (schema < WaypointFolders.SCHEMA) {
                require(!state.has("folder"));
                if (state.has("file")) {
                    String file = text(state.get("file"));
                    require(WaypointFolders.isLegacyFile(file) && folders.add(WaypointFolders.id(file)));
                }
            } else {
                require(!state.has("file"));
                if (state.has("folder")) {
                    String folder = text(state.get("folder"));
                    require(WaypointFolders.isId(folder) && folders.add(folder));
                }
            }
        }
        return profiles;
    }

    static int metadata(byte[] data) throws IOException {
        JsonElement root = parse(data);
        if (root.isJsonArray()) return waypoints(data, null);
        JsonObject object = root.getAsJsonObject();
        WaypointStyleMigration.schema(object, SchemaVersion.METADATA);
        require(object.has("schemaVersion") || object.has("Player") || object.has("waypoints"));
        if (object.has("Player")) {
            JsonObject player = object.getAsJsonObject("Player");
            for (String key : Set.of("X", "Y", "Z")) integer(player.get(key));
        }
        if (object.has("waypoints")) return waypoints(data, null);
        return object.has("Player") ? -1 : 0;
    }

    static int waypoints(byte[] data, String server) throws IOException {
        return waypoints(data, server, null);
    }

    static int waypoints(byte[] data, String server, String legacyServer) throws IOException {
        try (JsonReader in = reader(data)) {
            int schema = 0;
            int count = -1;
            boolean legacy = false;
            boolean object = in.peek() == JsonToken.BEGIN_OBJECT;
            Set<String> keys = new HashSet<>();
            if (object) in.beginObject();
            while (!object || in.hasNext()) {
                String key = object ? in.nextName() : "waypoints";
                require(keys.add(key));
                if (key.equals("schemaVersion")) {
                    schema = integer(value(in, 1));
                    require(schema >= 0 && schema <= WaypointStyleMigration.WAYPOINT_SCHEMA);
                } else if (key.equals("waypoints")) {
                    in.beginArray();
                    Set<UUID> ids = new HashSet<>();
                    count = 0;
                    while (in.hasNext()) {
                        JsonObject point = value(in, 2).getAsJsonObject();
                        integer(point.get("x"));
                        integer(point.get("y"));
                        integer(point.get("z"));
                        text(point.get("name"));
                        if (point.has("id")) {
                            String id = text(point.get("id"));
                            UUID uuid = UUID.fromString(id);
                            require(uuid.toString().equalsIgnoreCase(id) && ids.add(uuid));
                        } else legacy = true;
                        if (point.has("serverKey")) {
                            String scope = text(point.get("serverKey"));
                            require(server == null || scope.equals(server) || scope.equals(legacyServer)
                                    || scope.equals("singleplayer:.") && server.startsWith("singleplayer:"));
                        } else legacy = true;
                        if (point.has("profile")) require(!text(point.get("profile")).isBlank());
                        else legacy = true;
                        if (point.has("dimension")) require(!text(point.get("dimension")).isBlank());
                        else legacy = true;
                        if (point.has("colorArgb")) require(COLOR.matcher(text(point.get("colorArgb"))).matches());
                        else legacy = true;
                        if (point.has("presetId")) {
                            String id = text(point.get("presetId"));
                            require(Waypoint.validPresetId(id));
                        }
                        if (point.has("iconId")) {
                            String icon = text(point.get("iconId"));
                            require(icon.length() <= 256 && ICON.matcher(icon).matches());
                        }
                        count++;
                    }
                    in.endArray();
                } else value(in, 1);
                if (!object) break;
            }
            if (object) in.endObject();
            require(count >= 0 && (!legacy || schema < 2) && in.peek() == JsonToken.END_DOCUMENT);
            return count;
        }
    }
}
