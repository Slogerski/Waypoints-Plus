package pl.slogerski.waypointsplus.fabric;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;

import java.util.function.Consumer;

final class ShaderNativeQueue {
    private static SubmitNodeStorage queue;

    private ShaderNativeQueue() { }

    static void render(Minecraft minecraft, Consumer<SubmitNodeStorage> submit) {
        if (queue == null) queue = new SubmitNodeStorage();
        try {
            submit.accept(queue);
            var renderer = minecraft.gameRenderer;
            try (var prepared = renderer.featureRenderDispatcher().prepareFrame(queue)) {
                if (prepared.isEmpty()) return;
                try (var pass = ShaderPass.open(renderer.mainRenderTarget())) {
                    RenderSystem.bindDefaultUniforms(pass);
                    FeatureRenderDispatcher.renderAllFeatures(pass, prepared);
                }
            }
        } catch (RuntimeException | Error failure) {
            queue = null;
            throw failure;
        }
    }
}
