package pl.slogerski.waypointsplus.fabric;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeStorage;

import java.util.function.Consumer;

final class ShaderNativeQueue {
    private static SubmitNodeStorage queue;

    private ShaderNativeQueue() { }

    static void render(Minecraft minecraft, Consumer<SubmitNodeStorage> submit) {
        if (queue == null) queue = new SubmitNodeStorage();
        try {
            submit.accept(queue);
            minecraft.gameRenderer.featureRenderDispatcher().renderAllFeatures(queue);
        } catch (RuntimeException | Error failure) {
            queue = null;
            throw failure;
        }
    }
}
