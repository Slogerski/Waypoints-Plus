package pl.slogerski.waypointsplus.fabric;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gl.ShaderProgramKeys;

final class WaypointOverlayProgram {
    private WaypointOverlayProgram() { }

    static void bind() {
        RenderSystem.setShader(ShaderProgramKeys.POSITION_COLOR);
    }
}
