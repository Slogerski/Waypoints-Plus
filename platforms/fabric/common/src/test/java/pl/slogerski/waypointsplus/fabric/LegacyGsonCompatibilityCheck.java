package pl.slogerski.waypointsplus.fabric;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.reflect.TypeToken;
import pl.slogerski.waypointsplus.core.Waypoint;

import java.lang.reflect.Type;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

public final class LegacyGsonCompatibilityCheck {
    private LegacyGsonCompatibilityCheck() {
    }

    public static void main(String[] args) throws java.io.IOException {
        WaypointPersistenceCheck.run();
        Gson gson = new GsonBuilder()
                .registerTypeAdapter(Waypoint.class, new WaypointGsonAdapter())
                .create();
        Type listType = new TypeToken<List<Waypoint>>() { }.getType();
        String json = """
                [{
                  "id": "bb6a70f4-d76a-40ae-a211-c2814ab40825",
                  "name": "Home",
                  "serverKey": "example.net",
                  "profile": "Default",
                  "dimension": "minecraft:overworld",
                  "x": 12,
                  "y": 64,
                  "z": -30,
                  "colorArgb": "EE00F5FF"
                }]
                """;

        List<Waypoint> decoded = gson.fromJson(json, listType);
        require(decoded.size() == 1, "Expected one waypoint");
        Waypoint waypoint = decoded.get(0);
        require(waypoint.id().equals(UUID.fromString("bb6a70f4-d76a-40ae-a211-c2814ab40825")),
                "UUID was not preserved");
        require(waypoint.name().equals("Home"), "Name was not preserved");
        require(waypoint.x() == 12 && waypoint.y() == 64 && waypoint.z() == -30,
                "Coordinates were not preserved");

        List<Waypoint> roundTrip = gson.fromJson(gson.toJson(decoded, listType), listType);
        require(roundTrip.equals(decoded), "Waypoint JSON round trip changed data");
        verifyPresetImport(waypoint);
        PresetIconCatalogCheck.run();
        WaypointStyleMigrationCheck.run(gson, waypoint);
        WaypointSettings legacySettings = gson.fromJson("{\"scale\":1.0}", WaypointSettings.class);
        legacySettings.sanitize();
        require(legacySettings.schemaVersion == 1, "Legacy settings schema was not upgraded");
        require("default".equals(legacySettings.defaultWaypointPreset), "Old settings must keep the original default preset");
        require(legacySettings.topDonateExpanded, "Legacy settings should expand supporters by default");
        require(!legacySettings.metersOnly, "Legacy settings should keep automatic distance units");
        require(legacySettings.smartWaypoints, "Grouping should default to enabled");
        require(legacySettings.markerArgb == 0xFFFF7500, "Missing marker color must use the new default");
        for (int color : new int[]{0xCCDBDBD3, 0xFFC72424}) {
            WaypointSettings savedColor = gson.fromJson("{\"markerArgb\":" + color + "}", WaypointSettings.class);
            savedColor.sanitize();
            require(savedColor.markerArgb == color, "Saved marker colors must not be overwritten");
        }
        require(legacySettings.shaderMode == WaypointSettings.ShaderMode.AUTO && legacySettings.waypointGlow
                && legacySettings.laserGlow && legacySettings.glowIntensity == 50 && legacySettings.glowRadius == 3
                && legacySettings.glowDistance == 250, "Legacy shader settings defaults");
        WaypointSettings explicitShaders = gson.fromJson("""
                {"shaderMode":"INTEGRATED","waypointGlow":false,"laserGlow":false,"glowIntensity":25,"glowDistance":100}
                """, WaypointSettings.class);
        explicitShaders.sanitize();
        require(explicitShaders.shaderMode == WaypointSettings.ShaderMode.INTEGRATED
                && !explicitShaders.waypointGlow && !explicitShaders.laserGlow
                && explicitShaders.glowIntensity == 25 && explicitShaders.glowDistance == 100,
                "Saved shader choices must not be overwritten by new defaults");
        require(!gson.fromJson("{\"smartWaypoints\":false}", WaypointSettings.class).smartWaypoints,
                "Existing disabled grouping preference must be preserved");
        WaypointSettingsSnapshot originalSettings = WaypointSettingsSnapshot.capture(legacySettings);
        legacySettings.defaultWaypointPreset = WaypointPreset.SINGLE_ICON_ID;
        legacySettings.metersOnly = true;
        WaypointSettingsSnapshot metersSettings = WaypointSettingsSnapshot.capture(legacySettings);
        require(!originalSettings.equals(metersSettings), "Distance units must count as unsaved changes");
        WaypointSettings savedSettings = gson.fromJson(gson.toJson(legacySettings), WaypointSettings.class);
        require(savedSettings.metersOnly, "Meters-only preference was not preserved");
        require(WaypointPreset.SINGLE_ICON_ID.equals(savedSettings.defaultWaypointPreset), "Default preset was not persisted");
        originalSettings.restore(legacySettings);
        require(!legacySettings.metersOnly, "Discarding settings must restore distance units");
        require(WaypointPreset.SINGLE_ICON_ID.equals(legacySettings.defaultWaypointPreset),
                "Discarding unrelated settings must not undo the saved default preset");
        metersSettings.restore(legacySettings);
        require(legacySettings.metersOnly, "Restoring settings must preserve meters-only mode");
        legacySettings.resetDefaults();
        require(!legacySettings.metersOnly, "Reset must restore automatic distance units");
        require(legacySettings.smartWaypoints, "Reset must enable grouping");
        require(legacySettings.markerArgb == 0xFFFF7500, "Reset must restore the new marker color");
        verifyShaderSettings(gson, legacySettings);
        legacySettings.defaultWaypointPreset = "invalid";
        legacySettings.sanitize();
        require("default".equals(legacySettings.defaultWaypointPreset), "Invalid preset IDs must fall back to Default");
        require(PresetPreferences.marker(false, true) == 0xF30F60F1
                && PresetPreferences.marker(true, true) == 0xF33BEB14
                && PresetPreferences.marker(true, false) == 0xF33BEB14
                && PresetPreferences.marker(false, false) == 0, "Default and selection markers should stay distinct");
        require(PresetPreferences.sidebarWidth(420, 40) == 120
                && PresetPreferences.sidebarWidth(420, 76) == 136
                && PresetPreferences.sidebarWidth(300, 76) == 100, "Preset sidebar should fit the alias without crowding the screen");
        String deeplyNested = "[".repeat(65) + "]".repeat(65);
        try {
            WaypointTransfer.importText(deeplyNested);
            throw new AssertionError("Deep clipboard JSON was accepted");
        } catch (IllegalArgumentException expected) {
        }
        WaypointDistanceTextCheck.run();
        verifySessionVisibility(gson, legacySettings);
        pl.slogerski.waypointsplus.fabric.remote.RemoteContentCompatibilityCheck.run();
    }

    private static void verifyShaderSettings(Gson gson, WaypointSettings settings) {
        WaypointSettingsSnapshot original = WaypointSettingsSnapshot.capture(settings);
        settings.shaderMode = WaypointSettings.ShaderMode.INTEGRATED;
        settings.waypointGlow = true;
        settings.laserGlow = true;
        settings.glowIntensity = 80;
        settings.glowRadius = 8;
        settings.glowDistance = 600;
        WaypointSettingsSnapshot changed = WaypointSettingsSnapshot.capture(settings);
        require(!original.equals(changed), "Shader preferences must count as unsaved changes");
        WaypointSettings loaded = gson.fromJson(gson.toJson(settings), WaypointSettings.class);
        loaded.sanitize();
        require(changed.equals(WaypointSettingsSnapshot.capture(loaded)), "Shader settings JSON round trip");
        original.restore(settings);
        require(original.equals(WaypointSettingsSnapshot.capture(settings)), "Shader settings discard");
        loaded.shaderMode = null;
        loaded.glowIntensity = -1;
        loaded.glowRadius = Integer.MAX_VALUE;
        loaded.glowDistance = -100;
        loaded.sanitize();
        require(loaded.shaderMode == WaypointSettings.ShaderMode.AUTO && loaded.glowIntensity == 0
                && loaded.glowRadius == 12 && loaded.glowDistance == 1, "Invalid shader settings must be bounded");
        loaded.resetDefaults();
        require(loaded.waypointGlow && loaded.laserGlow && loaded.glowIntensity == 50
                && loaded.glowRadius == 3 && loaded.glowDistance == 250, "Shader settings reset");
    }

    private static void verifyPresetImport(Waypoint waypoint) {
        JsonObject root = JsonParser.parseString(WaypointTransfer.exportText(Collections.nCopies(68, waypoint)))
                .getAsJsonObject();
        for (int i = 0; i < 68; i++) {
            root.getAsJsonArray("waypoints").get(i).getAsJsonObject()
                    .addProperty("preset", new UUID(0, i).toString());
        }
        JsonObject names = new JsonObject();
        names.addProperty(new UUID(0, 0).toString(), "Original preset");
        root.add("presets", names);
        WaypointPresetTransfer.Payload imported = WaypointPresetTransfer.importText(root.toString());
        require(imported.selections().size() == 68, "Import must accept more than 67 preset references");
        require(imported.selections().get(67).preset().equals(new UUID(0, 67).toString()),
                "Missing preset reference was lost");
        require("Original preset".equals(imported.names().get(new UUID(0, 0).toString())),
                "Import must preserve supplied preset names");
    }

    private static void verifySessionVisibility(Gson gson, WaypointSettings settings) {
        String saved = gson.toJson(settings);
        require(!WaypointVisibility.hidden(), "Waypoints should be visible at startup");
        WaypointVisibility.toggle();
        require(WaypointVisibility.hidden(), "First press must hide waypoints");
        require(saved.equals(gson.toJson(settings)), "Hiding waypoints must not change saved settings");
        WaypointVisibility.toggle();
        require(!WaypointVisibility.hidden(), "Second press must show waypoints");
        WaypointVisibility.toggle();
        WaypointVisibility.reset();
        require(!WaypointVisibility.hidden(), "Leaving a world must restore visibility");
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
