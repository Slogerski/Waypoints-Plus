package pl.slogerski.waypointsplus.fabric;

import com.mojang.blaze3d.systems.RenderSystem;
import org.joml.Matrix4f;

final class ShaderProjection {
    private ShaderProjection() { }

    static void render(Matrix4f projection, Matrix4f view, Runnable draw) {
        var previous = RenderSystem.getProjectionMatrix();
        var previousType = RenderSystem.getProjectionType();
        var stack = RenderSystem.getModelViewStack();
        stack.pushMatrix();
        try {
            stack.set(view);
            RenderSystem.setProjectionMatrix(projection, com.mojang.blaze3d.systems.ProjectionType.PERSPECTIVE);
            draw.run();
        } finally {
            stack.popMatrix();
            RenderSystem.setProjectionMatrix(previous, previousType);
        }
    }
}
