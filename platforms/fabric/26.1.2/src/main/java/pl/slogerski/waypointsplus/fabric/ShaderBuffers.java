package pl.slogerski.waypointsplus.fabric;

import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.minecraft.client.renderer.MultiBufferSource;

final class ShaderBuffers {
    private static ByteBufferBuilder allocator;
    private static MultiBufferSource.BufferSource buffers;

    private ShaderBuffers() { }

    static void initialize() {
        if (!IrisSupport.installed()) return;
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> close());
    }

    private static void close() {
        if (allocator != null) allocator.close();
        allocator = null;
        buffers = null;
    }

    static MultiBufferSource.BufferSource buffers() {
        if (buffers == null) {
            allocator = new ByteBufferBuilder(786432);
            buffers = MultiBufferSource.immediate(allocator);
        }
        return buffers;
    }
}
