package pl.slogerski.waypointsplus.fabric;

import pl.slogerski.waypointsplus.fabric.WaypointRenderPlan.PreparedWaypoint;
import pl.slogerski.waypointsplus.fabric.WaypointRenderPlan.PresetBatch;

final class ShaderGlow {
    interface Drawer { void draw(WaypointLabel label, int color, float radius); }
    record Shape(float left, float top, float right, float bottom, boolean rounded) { }

    private ShaderGlow() { }

    static Shape shape(WaypointLabel label) {
        if (label.visiblePanel()) {
            return new Shape(label.panelLeft(), label.panelTop(), label.panelRight(), label.panelBottom(), label.roundedPanel());
        }
        return new Shape(label.visualLeft(), label.visualTop(), label.visualRight(), label.visualBottom(), false);
    }

    static void draw(WaypointRenderPlan plan, WaypointSettings settings, Drawer drawer) {
        if (!settings.waypointGlow || settings.glowIntensity == 0) return;
        double limit = (double) settings.glowDistance * settings.glowDistance;
        for (PreparedWaypoint point : plan.classic) draw(point, settings, limit, drawer);
        for (PresetBatch batch : plan.presets.values()) {
            for (PreparedWaypoint point : batch.visible) draw(point, settings, limit, drawer);
        }
    }

    private static void draw(PreparedWaypoint point, WaypointSettings settings, double limit, Drawer drawer) {
        PreparedWaypoint nearest = point.compact && point.stack != null ? point.stack.nearest : point;
        if (nearest == null || nearest.playerDistanceSquared > limit) return;
        WaypointLabel label = point.renderLabel();
        int color = WaypointGlow.color(label.marker(settings.markerArgb), settings.glowIntensity);
        if ((color >>> 24) != 0 && WaypointGlow.visible(label)) drawer.draw(label, color, settings.glowRadius);
    }
}
