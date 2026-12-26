package pl.slogerski.waypointsplus.fabric;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.command.OrderedRenderCommandQueueImpl;
import net.minecraft.client.render.command.RenderDispatcher;
import net.minecraft.client.util.BufferAllocator;

import java.util.function.Consumer;

final class ShaderQueue {
    private static OrderedRenderCommandQueueImpl queue;
    private static BufferAllocator allocator;
    private static VertexConsumerProvider.Immediate buffers;
    private static RenderDispatcher dispatcher;

    private ShaderQueue() { }

    static void initialize() {
        if (!IrisSupport.installed()) return;
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> close());
    }

    private static void close() {
        if (dispatcher != null) dispatcher.close();
        if (allocator != null) allocator.close();
        dispatcher = null;
        allocator = null;
        buffers = null;
        queue = null;
    }

    static void render(MinecraftClient client, Consumer<OrderedRenderCommandQueueImpl> submit) {
        if (dispatcher == null) {
            queue = new OrderedRenderCommandQueueImpl();
            allocator = new BufferAllocator(786432);
            buffers = VertexConsumerProvider.immediate(allocator);
            dispatcher = new RenderDispatcher(queue, client.getBlockRenderManager(), buffers,
                    client.getAtlasManager(), client.getBufferBuilders().getOutlineVertexConsumers(), buffers, client.textRenderer);
        }
        try {
            submit.accept(queue);
            dispatcher.render();
            buffers.draw();
        } finally {
            queue.clear();
        }
    }
}
