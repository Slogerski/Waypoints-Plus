package pl.slogerski.waypointsplus.fabric;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.TypeAdapter;
import com.google.gson.reflect.TypeToken;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import com.google.gson.stream.JsonWriter;
import pl.slogerski.waypointsplus.core.Waypoint;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.util.List;

final class WaypointFile {
    record Contents(int schema, List<Waypoint> waypoints) { }

    private final Gson gson;
    private final TypeAdapter<List<Waypoint>> entries;

    WaypointFile(Gson gson) {
        this.gson = gson;
        entries = gson.getAdapter(new TypeToken<List<Waypoint>>() { });
    }

    Contents read(Reader source) throws IOException {
        JsonReader in = gson.newJsonReader(source);
        int schema = 0;
        List<Waypoint> waypoints = null;
        if (in.peek() == JsonToken.BEGIN_ARRAY) {
            waypoints = entries.read(in);
        } else {
            in.beginObject();
            boolean seenSchema = false;
            while (in.hasNext()) {
                switch (in.nextName()) {
                    case "schemaVersion" -> {
                        if (seenSchema || in.peek() != JsonToken.NUMBER) throw new IOException("Invalid schema");
                        seenSchema = true;
                        JsonObject header = new JsonObject();
                        header.add("schemaVersion", JsonParser.parseReader(in));
                        schema = WaypointStyleMigration.schema(header, WaypointStyleMigration.WAYPOINT_SCHEMA);
                    }
                    case "waypoints" -> {
                        if (waypoints != null || in.peek() != JsonToken.BEGIN_ARRAY) throw new IOException("Invalid waypoint array");
                        waypoints = entries.read(in);
                    }
                    default -> in.skipValue();
                }
            }
            in.endObject();
        }
        if (waypoints == null || waypoints.contains(null) || in.peek() != JsonToken.END_DOCUMENT) {
            throw new IOException("Invalid waypoint file");
        }
        return new Contents(schema, waypoints);
    }

    void write(Writer target, List<Waypoint> values) throws IOException {
        JsonWriter out = gson.newJsonWriter(target);
        out.beginObject();
        out.name("schemaVersion").value(WaypointStyleMigration.WAYPOINT_SCHEMA);
        out.name("waypoints");
        entries.write(out, values);
        out.endObject();
        out.flush();
    }
}
