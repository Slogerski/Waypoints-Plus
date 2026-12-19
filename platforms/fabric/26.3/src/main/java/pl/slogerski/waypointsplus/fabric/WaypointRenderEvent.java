package pl.slogerski.waypointsplus.fabric;

import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.LevelRenderState;

final class WaypointRenderEvent {
    private WaypointRenderEvent() { }

    static void register(Listener listener) {
        LevelRenderEvents.COLLECT_SUBMITS.register(context -> listener.render(
                context.poseStack(), context.gameRenderer(), context.levelState(), context.submitNodeCollector()));
    }

    interface Listener {
        void render(PoseStack pose, GameRenderer gameRenderer, LevelRenderState levelState, SubmitNodeCollector submits);
    }
}
