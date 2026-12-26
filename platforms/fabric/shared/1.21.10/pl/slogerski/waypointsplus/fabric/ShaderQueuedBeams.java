package pl.slogerski.waypointsplus.fabric;

import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import pl.slogerski.waypointsplus.core.LaserVisibility;
import pl.slogerski.waypointsplus.fabric.WaypointRenderPlan.PreparedWaypoint;

import java.util.function.BiFunction;

final class ShaderQueuedBeams {
    private static final Identifier TEXTURE = Identifier.of("waypointsplus", "textures/white.png");

    private ShaderQueuedBeams() { }

    static void draw(WaypointRenderPlan plan, MatrixStack matrices, OrderedRenderCommandQueue queue,
                     Vec3d camera, LaserVisibility view, WaypointSettings settings, int bottomY, int topY,
                     boolean overlay, BiFunction<Identifier, Boolean, RenderLayer> layer) {
        if (view == null) return;
        float bottom = (float) (bottomY - camera.y), top = (float) (topY - camera.y);
        double limit = (double) settings.glowDistance * settings.glowDistance;
        RenderLayer core = layer.apply(TEXTURE, overlay), halo = layer.apply(TEXTURE, true);
        for (PreparedWaypoint point : plan.waypoints) {
            if (!view.isPotentiallyVisible(point.target.x, point.target.z)) continue;
            double dx = point.target.x - camera.x, dz = point.target.z - camera.z;
            int marker = point.label.marker(settings.markerArgb);
            int glow = settings.laserGlow && dx * dx + dz * dz <= limit ? WaypointGlow.color(marker, settings.glowIntensity) : 0;
            matrices.push();
            matrices.translate(dx, 0, dz);
            queue.getBatchingQueue(-2).submitCustom(matrices, core, (entry, vertices) -> {
                if (overlay && (glow >>> 24) != 0) WaypointGlow.laser(vertices, entry.getPositionMatrix(), bottom, top, glow, settings.glowRadius, dx, dz);
                WaypointGlow.beam(vertices, entry.getPositionMatrix(), bottom, top, 0xB0000000 | (marker & 0xFFFFFF), dx, dz);
            });
            if (!overlay && (glow >>> 24) != 0) queue.getBatchingQueue(-1).submitCustom(matrices, halo,
                    (entry, vertices) -> WaypointGlow.laser(vertices, entry.getPositionMatrix(), bottom, top, glow, settings.glowRadius, dx, dz));
            matrices.pop();
        }
    }
}
