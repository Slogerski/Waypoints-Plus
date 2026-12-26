package pl.slogerski.waypointsplus.fabric;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.render.GameRenderer;

final class WaypointOverlayProgram {
    private WaypointOverlayProgram() { }

    static void bind() {
        RenderSystem.setShader(GameRenderer::getPositionColorProgram);
    }
}
