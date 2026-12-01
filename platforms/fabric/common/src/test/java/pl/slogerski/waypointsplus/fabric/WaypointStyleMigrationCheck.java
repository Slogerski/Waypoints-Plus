package pl.slogerski.waypointsplus.fabric;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import pl.slogerski.waypointsplus.core.Waypoint;

import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

final class WaypointStyleMigrationCheck {
    private WaypointStyleMigrationCheck() { }

    static void run(Gson gson, Waypoint waypoint) throws IOException {
        var directory = Files.createTempDirectory("waypoints-style-check-");
        var presets = directory.resolve("presets.json");
        var backup = directory.resolve("presets-v1.json");
        String missingPreset = "bbad45b1-010a-4a67-9171-e2bc52dc7302";
        String secondPreset = "70c5844e-a9d7-4d60-86f6-c4597dea0bc7";
        UUID secondId = UUID.fromString("0b2bd7b9-d621-4d9e-a68c-7e9bb97c0727");
        Waypoint second = new Waypoint(secondId, "Second world", "second.example.net", "Default",
                "minecraft:overworld", -1, 100, 200, "FFC72424");
        String legacy = """
                {
                  "schemaVersion": 1,
                  "presets": [],
                  "assignments": {"%s":"%s","%s":"%s"},
                  "items": {"%s":"waypointsplus:unknown_icon","%s":"minecraft:spawner"}
                }
                """.formatted(waypoint.id(), missingPreset, secondId, secondPreset, waypoint.id(), secondId);
        try {
            var firstWorld = new ArrayList<>(List.of(waypoint));
            WaypointStyleMigration.apply(presets, firstWorld);
            require(firstWorld.get(0).equals(waypoint), "Absent sidecar changed the classic waypoint");

            Files.writeString(presets, legacy);
            var source = WaypointStyleMigration.read(presets);
            require(source.schema() == 1, "Legacy preset schema was not recognized");
            WaypointStyleMigration.apply(presets, firstWorld);
            var styled = firstWorld.get(0);
            require(styled.equals(waypoint.withStyle(missingPreset, "waypointsplus:unknown_icon")),
                    "Migration changed waypoint data or discarded an unknown preset or icon");
            require(gson.fromJson(gson.toJson(styled), Waypoint.class).equals(styled),
                    "Inline style fields were not preserved by Gson 2.8.9");
            Waypoint classicIcon = waypoint.withStyle("default", "minecraft:diamond");
            require(gson.fromJson(gson.toJson(classicIcon), Waypoint.class).equals(classicIcon),
                    "The Default preset lost its optional per-waypoint icon");
            require(!gson.toJsonTree(classicIcon).getAsJsonObject().has("presetId"),
                    "The classic preset should keep its implicit on-disk ID");
            require(styled.withScope("another.example.net", "Bases").iconId().equals(styled.iconId()),
                    "Changing scope discarded the icon");

            WaypointStyleMigration.preserve(presets, source);
            WaypointStyleMigration.preserve(presets, source);
            Files.writeString(presets, "{\"schemaVersion\":2,\"presets\":[]}");
            require(Files.readString(backup).equals(legacy), "Legacy assignments were not backed up verbatim");
            var secondWorld = new ArrayList<>(List.of(second));
            WaypointStyleMigration.apply(presets, secondWorld);
            require(secondWorld.get(0).equals(second.withStyle(secondPreset, "minecraft:spawner")),
                    "Opening a different world later could not recover its assignments");
            secondWorld.set(0, second.withStyle(missingPreset, "minecraft:diamond"));
            WaypointStyleMigration.apply(presets, secondWorld);
            require(secondWorld.get(0).equals(second.withStyle(missingPreset, "minecraft:diamond")),
                    "Legacy assignments overwrote an inline choice");

            Files.writeString(presets, legacy.replace("\"schemaVersion\": 1,", ""));
            require(WaypointStyleMigration.read(presets).schema() == 0, "Unversioned preset schema was not recognized");
            expectFailure(() -> WaypointStyleMigration.preserve(presets, WaypointStyleMigration.read(presets)));
            require(Files.readString(backup).equals(legacy), "Conflicting legacy data overwrote the backup");

            Files.writeString(presets, legacy.replace("\"assignments\": {", "\"assignments\": [{")
                    .replace("},\n  \"items\"", "}],\n  \"items\""));
            expectFailure(() -> WaypointStyleMigration.apply(presets, firstWorld));
            require(firstWorld.get(0).equals(styled), "Malformed assignments changed a waypoint before failure");
            require(WaypointStyleMigration.schema(new JsonObject(), WaypointStyleMigration.WAYPOINT_SCHEMA) == 0,
                    "Unversioned waypoint schema was not recognized");
            require(WaypointStyleMigration.schema(object("{\"schemaVersion\":2}"), WaypointStyleMigration.WAYPOINT_SCHEMA) == 2,
                    "Current waypoint schema was not recognized");
            expectFailure(() -> WaypointStyleMigration.schema(object("{\"schemaVersion\":3}"), WaypointStyleMigration.WAYPOINT_SCHEMA));
            expectFailure(() -> WaypointStyleMigration.schema(object("{\"schemaVersion\":1.5}"), WaypointStyleMigration.WAYPOINT_SCHEMA));
        } finally {
            Files.deleteIfExists(backup);
            Files.deleteIfExists(presets);
            Files.deleteIfExists(directory);
        }
    }

    private static JsonObject object(String json) {
        return JsonParser.parseString(json).getAsJsonObject();
    }

    private static void expectFailure(CheckedAction action) throws IOException {
        try {
            action.run();
            throw new AssertionError("Invalid migration data was accepted");
        } catch (IOException expected) {
        }
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private interface CheckedAction {
        void run() throws IOException;
    }
}
