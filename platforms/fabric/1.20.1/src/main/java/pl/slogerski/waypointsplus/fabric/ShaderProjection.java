package pl.slogerski.waypointsplus.fabric;

import com.mojang.blaze3d.systems.RenderSystem;
import org.joml.Matrix4f;

final class ShaderProjection {
    private ShaderProjection() { }

    static void render(Matrix4f projection, Matrix4f view, Runnable draw) {
        var previous = RenderSystem.getProjectionMatrix();
        var previousSorter = RenderSystem.getVertexSorting();
        var stack = RenderSystem.getModelViewStack();
        stack.push();
        try {
            stack.peek().getPositionMatrix().set(view);
            RenderSystem.applyModelViewMatrix();
            RenderSystem.setProjectionMatrix(projection, com.mojang.blaze3d.systems.VertexSorter.BY_DISTANCE);
            draw.run();
        } finally {
            stack.pop();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.setProjectionMatrix(previous, previousSorter);
        }
    }
}
