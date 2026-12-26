package pl.slogerski.waypointsplus.fabric;

import com.google.gson.Gson;
import com.google.gson.JsonObject;

import java.io.IOException;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class StoredPresets {
    private static final Gson GSON = new Gson();
    private int schemaVersion;
    List<WaypointPreset> presets;
    Map<String, WaypointPreset> builtInOverrides;

    private StoredPresets() { }

    StoredPresets(int schemaVersion, List<WaypointPreset> presets, Map<String, WaypointPreset> overrides) {
        this.schemaVersion = schemaVersion;
        this.presets = presets;
        this.builtInOverrides = overrides.isEmpty() ? null : overrides;
    }

    static int check(byte[] data) throws IOException {
        return read(data).presets.size();
    }

    static StoredPresets read(byte[] data) throws IOException {
        if (data.length > WaypointStyleMigration.MAX_PRESET_BYTES) throw new IOException("Presets too large");
        JsonObject root = BackupValidation.parse(data).getAsJsonObject();
        int schema = WaypointStyleMigration.schema(root, WaypointStyleMigration.PRESET_SCHEMA);
        if (!root.has("presets") || root.getAsJsonArray("presets").size() > WaypointPresetStore.MAX_PRESETS) {
            throw new IOException("Invalid preset list");
        }
        StoredPresets result = GSON.fromJson(root, StoredPresets.class);
        Set<String> ids = new HashSet<>();
        for (int i = 0; i < result.presets.size(); i++) {
            WaypointPreset preset = result.presets.get(i);
            validate(root.getAsJsonArray("presets").get(i).getAsJsonObject(), preset, schema);
            if ("default".equals(preset.id) || !ids.add(preset.id)) throw new IOException("Invalid preset ID");
        }
        ids.add(WaypointPreset.DEFAULT_ICON_ID);
        ids.add(WaypointPreset.SINGLE_ICON_ID);
        ids.add(WaypointPreset.DESIGNED_ID);
        if (ids.size() > WaypointPresetStore.MAX_PRESETS) throw new IOException("Too many presets");
        if (result.builtInOverrides != null) {
            if (result.builtInOverrides.size() > 4) throw new IOException("Too many preset overrides");
            for (var entry : result.builtInOverrides.entrySet()) {
                String id = entry.getKey();
                WaypointPreset preset = entry.getValue();
                if (!WaypointPreset.builtIn(id) || preset == null || !id.equals(preset.id)) {
                    throw new IOException("Invalid override");
                }
                validate(root.getAsJsonObject("builtInOverrides").getAsJsonObject(id), preset, schema);
            }
        }
        return result;
    }

    private static void validate(JsonObject raw, WaypointPreset preset, int schema) throws IOException {
        if (!raw.has("id") || !raw.has("name") || preset == null || !preset.valid()) {
            throw new IOException("Invalid preset");
        }
        if (schema == WaypointStyleMigration.PRESET_SCHEMA) {
            for (String key : List.of("item", "label", "distance", "coordinates", "profile", "icon")) {
                if (!raw.has(key)) throw new IOException("Missing preset field: " + key);
            }
        }
        WaypointPresetStore.validateImage(preset);
    }
}
