package pl.slogerski.waypointsplus.fabric;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import pl.slogerski.waypointsplus.core.Waypoint;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class WaypointPresetTransfer {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final int MAX_CHARS = 4 * 1024 * 1024;

    private WaypointPresetTransfer() { }

    static String exportText(List<Waypoint> waypoints) {
        if (waypoints.isEmpty() || waypoints.size() > 10000) throw new IllegalArgumentException();
        JsonObject root = JsonParser.parseString(WaypointTransfer.exportText(waypoints)).getAsJsonObject();
        JsonObject presets = new JsonObject();
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < waypoints.size(); i++) {
            Waypoint waypoint = waypoints.get(i);
            String id = waypoint.presetId();
            JsonObject value = root.getAsJsonArray("waypoints").get(i).getAsJsonObject();
            if (!"default".equals(id)) {
                if (seen.add(id)) {
                    WaypointPreset preset = WaypointPresetStore.find(id);
                    if (preset != null) presets.addProperty(id, preset.name);
                }
                value.addProperty("preset", id);
            }
            if (!waypoint.iconId().isEmpty()) value.addProperty("item", waypoint.iconId());
        }
        if (presets.size() != 0) root.add("presets", presets);
        String text = GSON.toJson(root);
        if (text.length() > MAX_CHARS) throw new IllegalArgumentException();
        return text;
    }

    static Payload importText(String text) {
        List<WaypointTransfer.Entry> entries = WaypointTransfer.importText(text);
        JsonObject root = JsonParser.parseString(text).getAsJsonObject();
        Map<String, String> names = new LinkedHashMap<>();
        if (root.has("presets")) {
            if (!root.get("presets").isJsonObject()) throw new IllegalArgumentException();
            JsonObject presets = root.getAsJsonObject("presets");
            if (presets.size() > 67) throw new IllegalArgumentException();
            for (var entry : presets.entrySet()) {
                String name = string(entry.getValue());
                if (!validId(entry.getKey()) || name.isBlank() || name.length() > 64
                        || name.chars().anyMatch(Character::isISOControl)) throw new IllegalArgumentException();
                names.put(entry.getKey(), name);
            }
        }
        List<Selection> selections = new ArrayList<>(entries.size());
        for (JsonElement element : root.getAsJsonArray("waypoints")) {
            JsonObject value = element.getAsJsonObject();
            String preset = value.has("preset") ? string(value.get("preset")) : "default";
            if (!validId(preset)) throw new IllegalArgumentException();
            String item = value.has("item") ? string(value.get("item")) : "";
            if (item.length() > 256) throw new IllegalArgumentException();
            if (!item.isEmpty() && !WaypointPresetStore.validItem(item)) item = "";
            selections.add(new Selection(preset, item));
        }
        return new Payload(entries, List.copyOf(selections), Map.copyOf(names));
    }

    private static String string(JsonElement value) {
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()) throw new IllegalArgumentException();
        return value.getAsString();
    }

    private static boolean validId(String id) {
        return id != null && id.matches("default|[0-9a-fA-F-]{36}");
    }

    record Selection(String preset, String item) { }

    record Payload(List<WaypointTransfer.Entry> entries, List<Selection> selections,
                   Map<String, String> names) {
        Payload withEntries(List<WaypointTransfer.Entry> values) {
            if (values.size() != selections.size()) throw new IllegalArgumentException();
            return new Payload(values, selections, names);
        }

        List<String> missingPresets() {
            Set<String> missing = new LinkedHashSet<>();
            Map<String, Boolean> known = new LinkedHashMap<>();
            for (Selection selection : selections) {
                String preset = selection.preset();
                if (!"default".equals(preset) && !known.computeIfAbsent(preset, WaypointPresetStore::contains)) {
                    missing.add(preset);
                }
            }
            return List.copyOf(missing);
        }

        Payload remapPresets(Map<String, String> replacements) {
            List<Selection> resolved = new ArrayList<>(selections.size());
            Map<String, WaypointPreset> definitions = new LinkedHashMap<>();
            for (Selection selection : selections) {
                String id = replacements.getOrDefault(selection.preset(), selection.preset());
                WaypointPreset preset = definitions.computeIfAbsent(id, WaypointPresetStore::find);
                if (!"default".equals(id) && preset == null) throw new IllegalArgumentException();
                boolean keepsDefaultIcon = "default".equals(id) && id.equals(selection.preset());
                String item = keepsDefaultIcon || (preset != null && preset.icon && !preset.pngIcon) ? selection.item() : "";
                resolved.add(new Selection(id, item));
            }
            return new Payload(entries, List.copyOf(resolved), names);
        }
    }
}
