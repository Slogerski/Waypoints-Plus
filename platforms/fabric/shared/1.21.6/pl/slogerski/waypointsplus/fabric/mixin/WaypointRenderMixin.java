package pl.slogerski.waypointsplus.fabric.mixin;

import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.RenderTickCounter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import pl.slogerski.waypointsplus.fabric.WaypointHudRenderer;

@Mixin(GameRenderer.class)
abstract class WaypointRenderMixin {
    @Inject(method = "renderWorld", at = @At("HEAD"))
    private void beginWorld(RenderTickCounter tickCounter, CallbackInfo ci) {
        WaypointHudRenderer.beginWorld();
    }

    @Inject(method = "renderWorld", at = @At(value = "INVOKE", shift = At.Shift.AFTER,
            target = "Lnet/minecraft/client/render/WorldRenderer;render(Lnet/minecraft/client/util/ObjectAllocator;Lnet/minecraft/client/render/RenderTickCounter;ZLnet/minecraft/client/render/Camera;Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;Lcom/mojang/blaze3d/buffers/GpuBufferSlice;Lorg/joml/Vector4f;Z)V"))
    private void renderLasers(RenderTickCounter tickCounter, CallbackInfo ci) {
        WaypointHudRenderer.renderOverlayLasers();
    }

    @Inject(method = "render", at = @At(value = "INVOKE", shift = At.Shift.AFTER,
            target = "Lnet/minecraft/client/render/GameRenderer;renderWorld(Lnet/minecraft/client/render/RenderTickCounter;)V"))
    private void renderMarkers(RenderTickCounter tickCounter, boolean tick, CallbackInfo ci) {
        WaypointHudRenderer.renderOverlayMarkers();
    }
}
