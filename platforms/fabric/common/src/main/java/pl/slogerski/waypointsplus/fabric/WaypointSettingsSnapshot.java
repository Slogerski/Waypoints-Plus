package pl.slogerski.waypointsplus.fabric;

record WaypointSettingsSnapshot(
        boolean enabled,
        boolean background,
        boolean showCoordinates,
        boolean showDistance,
        boolean metersOnly,
        boolean laserEnabled,
        boolean deathWaypoints,
        boolean menuBackground,
        boolean crossDimensionWaypoints,
        float scale,
        int markerArgb,
        int textArgb,
        boolean matchTextToBorder,
        int backgroundArgb,
        int markerTintPercent,
        boolean smartWaypoints,
        int smartDistance,
        WaypointSettings.ShaderMode shaderMode,
        boolean waypointGlow,
        boolean laserGlow,
        int glowIntensity,
        int glowRadius,
        int glowDistance
) {
    static WaypointSettingsSnapshot capture(WaypointSettings settings) {
        return new WaypointSettingsSnapshot(
                settings.enabled,
                settings.background,
                settings.showCoordinates,
                settings.showDistance,
                settings.metersOnly,
                settings.laserEnabled,
                settings.deathWaypoints,
                settings.menuBackground,
                settings.crossDimensionWaypoints,
                settings.scale,
                settings.markerArgb,
                settings.textArgb,
                settings.matchTextToBorder,
                settings.backgroundArgb,
                settings.markerTintPercent,
                settings.smartWaypoints,
                settings.smartDistance,
                settings.shaderMode,
                settings.waypointGlow,
                settings.laserGlow,
                settings.glowIntensity,
                settings.glowRadius,
                settings.glowDistance
        );
    }

    void restore(WaypointSettings settings) {
        settings.enabled = enabled;
        settings.background = background;
        settings.showCoordinates = showCoordinates;
        settings.showDistance = showDistance;
        settings.metersOnly = metersOnly;
        settings.laserEnabled = laserEnabled;
        settings.deathWaypoints = deathWaypoints;
        settings.menuBackground = menuBackground;
        settings.crossDimensionWaypoints = crossDimensionWaypoints;
        settings.scale = scale;
        settings.markerArgb = markerArgb;
        settings.textArgb = textArgb;
        settings.matchTextToBorder = matchTextToBorder;
        settings.backgroundArgb = backgroundArgb;
        settings.markerTintPercent = markerTintPercent;
        settings.smartWaypoints = smartWaypoints;
        settings.smartDistance = smartDistance;
        settings.shaderMode = shaderMode;
        settings.waypointGlow = waypointGlow;
        settings.laserGlow = laserGlow;
        settings.glowIntensity = glowIntensity;
        settings.glowRadius = glowRadius;
        settings.glowDistance = glowDistance;
    }
}
