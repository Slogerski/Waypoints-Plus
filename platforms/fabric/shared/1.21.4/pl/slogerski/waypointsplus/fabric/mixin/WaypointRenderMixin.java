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

    @Inject(method = "renderWorld", at = {
            @At(value = "INVOKE", shift = At.Shift.AFTER,
                    target = "Lnet/minecraft/client/render/WorldRenderer;render(Lnet/minecraft/client/util/ObjectAllocator;Lnet/minecraft/client/render/RenderTickCounter;ZLnet/minecraft/client/render/Camera;Lnet/minecraft/client/render/GameRenderer;Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;)V"),
            @At(value = "INVOKE", shift = At.Shift.AFTER, remap = false,
                    target = "Lnet/minecraft/class_761;method_22710(Lnet/minecraft/class_9922;Lnet/minecraft/class_9779;ZLnet/minecraft/class_4184;Lnet/minecraft/class_757;Lnet/minecraft/class_765;Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;)V")
    })
    private void renderLasers(CallbackInfo ci) {
        ShaderFrame.renderLasers();
    }

    @Inject(method = "render", at = @At(value = "INVOKE", shift = At.Shift.AFTER,
            target = "Lnet/minecraft/client/render/GameRenderer;renderWorld(Lnet/minecraft/client/render/RenderTickCounter;)V"))
    private void renderMarkers(CallbackInfo ci) {
        ShaderFrame.renderMarkers();
    }
}
