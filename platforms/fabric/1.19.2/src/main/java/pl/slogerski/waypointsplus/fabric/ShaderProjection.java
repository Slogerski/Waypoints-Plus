package pl.slogerski.waypointsplus.fabric;

import com.mojang.blaze3d.systems.RenderSystem;
import org.joml.Matrix4f;

final class ShaderProjection {
    private ShaderProjection() { }

    static void render(Matrix4f projection, Matrix4f view, Runnable draw) {
        var previous = RenderSystem.getProjectionMatrix().copy();
        var stack = RenderSystem.getModelViewStack();
        stack.push();
        try {
            stack.peek().getPositionMatrix().load(PresetMatrices.write(view));
            RenderSystem.applyModelViewMatrix();
            RenderSystem.setProjectionMatrix(PresetMatrices.write(projection));
            draw.run();
        } finally {
            stack.pop();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.setProjectionMatrix(previous);
        }
    }
}
