package pl.slogerski.waypointsplus.fabric;

import com.mojang.blaze3d.systems.RenderSystem;
import org.joml.Matrix4f;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.minecraft.client.renderer.ProjectionMatrixBuffer;

final class ShaderProjection {
    private ShaderProjection() { }
    private static ProjectionMatrixBuffer buffer;

    static void initialize() {
        if (!IrisSupport.installed()) return;
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> {
            if (buffer != null) {
                buffer.close();
                buffer = null;
            }
        });
    }

    static void render(Matrix4f projection, Matrix4f view, Runnable draw) {
        var previous = RenderSystem.getProjectionMatrixBuffer();
        if (previous == null) return;
        var previousType = RenderSystem.getProjectionType();
        if (buffer == null) buffer = new ProjectionMatrixBuffer("Waypoints Plus shader projection");
        var stack = RenderSystem.getModelViewStack();
        stack.pushMatrix();
        try {
            stack.set(view);
            RenderSystem.setProjectionMatrix(buffer.getBuffer(projection), com.mojang.blaze3d.ProjectionType.PERSPECTIVE);
            draw.run();
        } finally {
            stack.popMatrix();
            RenderSystem.setProjectionMatrix(previous, previousType);
        }
    }
}
