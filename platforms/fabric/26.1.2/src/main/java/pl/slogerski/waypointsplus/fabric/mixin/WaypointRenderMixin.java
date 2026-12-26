package pl.slogerski.waypointsplus.fabric.mixin;

import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import pl.slogerski.waypointsplus.fabric.ShaderFrame;

@Mixin(GameRenderer.class)
abstract class WaypointRenderMixin {
    @Inject(method = "renderLevel", at = @At("HEAD"))
    private void beginWorld(CallbackInfo ci) {
        ShaderFrame.clear();
    }

    @Inject(method = "render", at = @At(value = "INVOKE", shift = At.Shift.AFTER,
            target = "Lnet/minecraft/client/renderer/GameRenderer;renderLevel(Lnet/minecraft/client/DeltaTracker;)V"))
    private void renderMarkers(CallbackInfo ci) {
        ShaderFrame.renderMarkers();
    }
}
