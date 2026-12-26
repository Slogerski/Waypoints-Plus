package pl.slogerski.waypointsplus.fabric;

import pl.slogerski.waypointsplus.core.Waypoint;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

final class WaypointSettings {
    int schemaVersion = SchemaVersion.SETTINGS;
    boolean enabled = true;
    boolean background = true;
    boolean showCoordinates = false;
    boolean hideFormCoordinates = false;
    boolean defaultPresetFavorite = false;
    String defaultWaypointPreset = "default";
    boolean showDistance = true;
    boolean metersOnly = false;
    boolean laserEnabled = false;
    boolean deathWaypoints = false;
    boolean menuBackground = true;
    boolean crossDimensionWaypoints = true;
    boolean smartWaypoints = true;
    int smartDistance = 250;
    ShaderMode shaderMode = ShaderMode.AUTO;
    boolean waypointGlow = true;
    boolean laserGlow = true;
    int glowIntensity = 50;
    int glowRadius = 3;
    int glowDistance = 250;
    boolean topDonateExpanded = true;
    String language = "en";
    float scale = 1.15f;
    int markerArgb = 0xFFFF7500;
    int textArgb = 0xFFE0E0E0;
    boolean matchTextToBorder = true;
    int backgroundArgb = 0xE01C1C1C;
    int markerTintPercent = 25;
    List<String> waypointColorHistory = new ArrayList<>();

    void resetDefaults() {
        schemaVersion = SchemaVersion.SETTINGS;
        enabled = true;
        background = true;
        showCoordinates = false;
        showDistance = true;
        metersOnly = false;
        laserEnabled = false;
        deathWaypoints = false;
        menuBackground = true;
        crossDimensionWaypoints = true;
        smartWaypoints = true;
        smartDistance = 250;
        resetShaders();
        language = "en";
        scale = 1.15f;
        markerArgb = 0xFFFF7500;
        textArgb = 0xFFE0E0E0;
        matchTextToBorder = true;
        backgroundArgb = 0xE01C1C1C;
        markerTintPercent = 25;
    }

    void sanitize() {
        if (schemaVersion <= 0) schemaVersion = SchemaVersion.SETTINGS;
        if (!Waypoint.validPresetId(defaultWaypointPreset)) {
            defaultWaypointPreset = "default";
        }
        scale = Math.max(0.25f, Math.min(4.0f, scale));
        markerTintPercent = Math.max(0, Math.min(100, markerTintPercent));
        if (smartDistance < 1 || smartDistance > 100000) smartDistance = 250;
        if (shaderMode == null) shaderMode = ShaderMode.AUTO;
        glowIntensity = Math.max(0, Math.min(100, glowIntensity));
        glowRadius = Math.max(1, Math.min(12, glowRadius));
        glowDistance = Math.max(1, Math.min(1000, glowDistance));
        if (!"pl".equals(language)) language = "en";
        if (waypointColorHistory == null) waypointColorHistory = new ArrayList<>();
        List<String> sanitizedColors = new ArrayList<>();
        for (String color : waypointColorHistory) {
            if (color == null) continue;
            String normalized = color.replace("#", "").toUpperCase(Locale.ROOT);
            if (!normalized.matches("[0-9A-F]{8}") || sanitizedColors.contains(normalized)) continue;
            sanitizedColors.add(normalized);
            if (sanitizedColors.size() == 8) break;
        }
        waypointColorHistory = sanitizedColors;
    }

    void rememberWaypointColor(String color) {
        String normalized = color.replace("#", "").toUpperCase(Locale.ROOT);
        if (!normalized.matches("[0-9A-F]{8}")) return;
        waypointColorHistory.removeIf(normalized::equalsIgnoreCase);
        waypointColorHistory.add(0, normalized);
        if (waypointColorHistory.size() > 8) waypointColorHistory = new ArrayList<>(waypointColorHistory.subList(0, 8));
    }

    void resetShaders() {
        shaderMode = ShaderMode.AUTO;
        waypointGlow = laserGlow = true;
        glowIntensity = 50;
        glowRadius = 3;
        glowDistance = 250;
    }

    enum ShaderMode { AUTO, OVERLAY, INTEGRATED }
}
