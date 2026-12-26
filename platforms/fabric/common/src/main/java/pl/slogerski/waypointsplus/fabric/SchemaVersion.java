package pl.slogerski.waypointsplus.fabric;

import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;

record SchemaVersion(int found, int supported) {
    static final int SETTINGS = 1;
    static final int METADATA = 1;
    static final int LANGUAGE = 1;

    static SchemaVersion newer(Path file, String server, byte[] bytes) {
        String name = file.getFileName().toString();
        int supported = server != null ? WaypointStyleMigration.WAYPOINT_SCHEMA : switch (name) {
            case "profiles.json" -> WaypointFolders.SCHEMA;
            case "presets.json" -> WaypointStyleMigration.PRESET_SCHEMA;
            case "settings.json" -> SETTINGS;
            case "language.json" -> LANGUAGE;
            case "waypoints.json" -> METADATA;
            default -> -1;
        };
        if (supported < 0) return null;
        try (JsonReader in = new JsonReader(new InputStreamReader(new ByteArrayInputStream(bytes), StandardCharsets.UTF_8.newDecoder()))) {
            int version = read(in, server == null && name.equals("profiles.json"));
            if (in.peek() == JsonToken.END_DOCUMENT && version > supported) return new SchemaVersion(version, supported);
        } catch (IOException | RuntimeException ignored) { }
        return null;
    }

    private static int read(JsonReader in, boolean profiles) throws IOException {
        int version = 0;
        in.beginObject();
        while (in.hasNext()) {
            String key = in.nextName();
            if (key.equals("schemaVersion") && in.peek() == JsonToken.NUMBER) {
                version = Math.max(version, new BigDecimal(in.nextString()).intValueExact());
            } else if (profiles && in.peek() == JsonToken.BEGIN_OBJECT) {
                version = Math.max(version, read(in, false));
            } else in.skipValue();
        }
        in.endObject();
        return version;
    }
}
