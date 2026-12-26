package pl.slogerski.waypointsplus.fabric.mixin;

import net.minecraft.client.render.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import pl.slogerski.waypointsplus.fabric.ShaderFrame;

@Mixin(GameRenderer.class)
abstract class WaypointRenderMixin {
    @Inject(method = "renderWorld", at = @At("HEAD"))
    private void beginWorld(CallbackInfo ci) {
        ShaderFrame.clear();
    }

    @Inject(method = "renderWorld", at = @At(value = "INVOKE", shift = At.Shift.AFTER,
            target = "Lnet/minecraft/client/render/WorldRenderer;render(Lnet/minecraft/client/util/math/MatrixStack;FJZLnet/minecraft/client/render/Camera;Lnet/minecraft/client/render/GameRenderer;Lnet/minecraft/client/render/LightmapTextureManager;Lnet/minecraft/util/math/Matrix4f;)V"))
    private void renderLasers(CallbackInfo ci) {
        ShaderFrame.renderLasers();
    }

    @Inject(method = "render", at = @At(value = "INVOKE", shift = At.Shift.AFTER,
            target = "Lnet/minecraft/client/render/GameRenderer;renderWorld(FJLnet/minecraft/client/util/math/MatrixStack;)V"))
    private void renderMarkers(CallbackInfo ci) {
        ShaderFrame.renderMarkers();
    }
}
