package pl.slogerski.waypointsplus.fabric;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import pl.slogerski.waypointsplus.core.LaserVisibility;
import pl.slogerski.waypointsplus.fabric.WaypointRenderPlan.PreparedWaypoint;

final class ShaderNativeBeams {
    static final Identifier WHITE = Identifier.fromNamespaceAndPath("waypointsplus", "textures/white.png");

    private ShaderNativeBeams() { }

    static void draw(WaypointRenderPlan plan, PoseStack pose, SubmitNodeCollector submits,
                     Vec3 camera, LaserVisibility view, WaypointSettings settings, int bottomY, int topY) {
        if (view == null) return;
        float bottom = (float) (bottomY - camera.y), top = (float) (topY - camera.y);
        double limit = (double) settings.glowDistance * settings.glowDistance;
        RenderType core = RenderTypes.beaconBeam(WHITE, false), halo = RenderTypes.beaconBeam(WHITE, true);
        for (PreparedWaypoint point : plan.waypoints) {
            if (!view.isPotentiallyVisible(point.target.x, point.target.z)) continue;
            double dx = point.target.x - camera.x, dz = point.target.z - camera.z;
            int marker = point.label.marker(settings.markerArgb);
            int glow = settings.laserGlow && dx * dx + dz * dz <= limit ? WaypointGlow.color(marker, settings.glowIntensity) : 0;
            pose.pushPose();
            pose.translate(dx, 0, dz);
            submits.order(-2).submitCustomGeometry(pose, core,
                    (entry, vertices) -> WaypointGlow.beam(vertices, entry.pose(), bottom, top, 0xB0000000 | (marker & 0xFFFFFF), dx, dz));
            if ((glow >>> 24) != 0) submits.order(-1).submitCustomGeometry(pose, halo,
                    (entry, vertices) -> WaypointGlow.laser(vertices, entry.pose(), bottom, top, glow, settings.glowRadius, dx, dz));
            pose.popPose();
        }
    }
}
