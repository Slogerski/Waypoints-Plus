package pl.slogerski.waypointsplus.fabric;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.commands.RenderPass;
import net.minecraft.client.renderer.RenderPassLayouts;

final class ShaderPass {
    private ShaderPass() { }

    static RenderPass open(RenderTarget target) {
        return RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "Waypoints Plus shader overlay",
                RenderPassLayouts.COLOR_DEPTH, target.getColorTextureView(), target.getDepthTextureView());
    }
}
