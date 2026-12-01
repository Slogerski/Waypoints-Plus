package pl.slogerski.waypointsplus.fabric;

final class PresetPreferences {
    static final int SELECTED_MARKER = 0xF33BEB14;
    static final int DEFAULT_MARKER = 0xF30F60F1;

    private PresetPreferences() { }

    static String defaultId(WaypointSettings settings) {
        return WaypointPresetStore.contains(settings.defaultWaypointPreset) ? settings.defaultWaypointPreset : "default";
    }

    static boolean toggleFavorite(WaypointPreset preset, Runnable saveSettings) {
        if (!"default".equals(preset.id)) return WaypointPresetStore.favorite(preset.id, !preset.favorite);
        WaypointSettings settings = WaypointsPlusClient.config().settings();
        settings.defaultPresetFavorite = !settings.defaultPresetFavorite;
        saveSettings.run();
        return true;
    }

    static boolean setDefault(String id, WaypointSettings settings, Runnable saveSettings) {
        if (!WaypointPresetStore.contains(id)) return false;
        if (!id.equals(settings.defaultWaypointPreset)) {
            settings.defaultWaypointPreset = id;
            saveSettings.run();
        }
        return true;
    }

    static int marker(boolean selected, boolean defaultPreset) {
        return selected ? SELECTED_MARKER : defaultPreset ? DEFAULT_MARKER : 0;
    }

    static int sidebarWidth(int screenWidth, int classicLabelWidth) {
        return Math.min(Math.max(120, classicLabelWidth + 60), screenWidth / 3);
    }
}
