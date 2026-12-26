package pl.slogerski.waypointsplus.fabric;

import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import pl.slogerski.waypointsplus.core.LaserVisibility;
import pl.slogerski.waypointsplus.fabric.WaypointRenderPlan.PreparedWaypoint;

final class ShaderBeams {
    private static final Identifier TEXTURE = Identifier.tryParse("waypointsplus:textures/white.png");

    private ShaderBeams() { }

    static void draw(WaypointRenderPlan plan, MatrixStack matrices, VertexConsumerProvider.Immediate buffers,
                     Vec3d camera, LaserVisibility view, WaypointSettings settings,
                     int bottomY, int topY, boolean overlay) {
        if (view == null) return;
        boolean glow = settings.laserGlow && settings.glowIntensity > 0;
        draw(plan, matrices, buffers, camera, view, settings, bottomY, topY,
                RenderLayer.getBeaconBeam(TEXTURE, overlay), true, overlay && glow);
        if (!overlay && glow) draw(plan, matrices, buffers, camera, view, settings, bottomY, topY,
                RenderLayer.getBeaconBeam(TEXTURE, true), false, true);
    }

    static void draw(WaypointRenderPlan plan, MatrixStack matrices, VertexConsumerProvider.Immediate buffers,
                             Vec3d camera, LaserVisibility view, WaypointSettings settings, int bottomY, int topY,
                             RenderLayer layer, boolean beam, boolean glow) {
        float bottom = (float) (bottomY - camera.y), top = (float) (topY - camera.y);
        double limit = (double) settings.glowDistance * settings.glowDistance;
        VertexConsumer vertices = null;
        for (PreparedWaypoint point : plan.waypoints) {
            if (!view.isPotentiallyVisible(point.target.x, point.target.z)) continue;
            double dx = point.target.x - camera.x, dz = point.target.z - camera.z;
            int marker = point.label.marker(settings.markerArgb);
            int color = glow && dx * dx + dz * dz <= limit ? WaypointGlow.color(marker, settings.glowIntensity) : 0;
            if (!beam && (color >>> 24) == 0) continue;
            if (vertices == null) vertices = buffers.getBuffer(layer);
            matrices.push();
            matrices.translate(dx, 0, dz);
            var matrix = matrices.peek().getPositionMatrix();
            if ((color >>> 24) != 0) WaypointGlow.laser(vertices, matrix, bottom, top, color, settings.glowRadius, dx, dz);
            if (beam) WaypointGlow.beam(vertices, matrix, bottom, top, 0xB0000000 | (marker & 0xFFFFFF), dx, dz);
            matrices.pop();
        }
        if (vertices != null) buffers.draw(layer);
    }
}
