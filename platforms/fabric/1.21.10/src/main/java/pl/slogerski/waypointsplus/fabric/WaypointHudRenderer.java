package pl.slogerski.waypointsplus.fabric;

import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.command.RenderCommandQueue;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.resource.ResourceManager;
import net.minecraft.resource.ResourceType;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import pl.slogerski.waypointsplus.core.LaserVisibility;
import pl.slogerski.waypointsplus.core.WaypointIconStack;
import pl.slogerski.waypointsplus.core.WaypointRenderLifecycle;
import pl.slogerski.waypointsplus.fabric.WaypointRenderPlan.DisplayTarget;
import pl.slogerski.waypointsplus.fabric.WaypointRenderPlan.PreparedWaypoint;
import pl.slogerski.waypointsplus.fabric.WaypointRenderPlan.PresetBatch;
import pl.slogerski.waypointsplus.fabric.WaypointRenderPlan.SmartStack;

final class WaypointHudRenderer {
    private static final WaypointTextShaders TEXT_SHADERS = new WaypointTextShaders();
    private static final WaypointRenderPlan PLAN = new WaypointRenderPlan(
            (label, settings, distance) -> label.update(MinecraftClient.getInstance().textRenderer, settings, distance));
    private static final WaypointRenderLifecycle LIFECYCLE = new WaypointRenderLifecycle();
    private static final Runnable CLEAR_CACHE = WaypointHudRenderer::clearCache;

    private WaypointHudRenderer() { }

    static void register() {
        ResourceManagerHelper.get(ResourceType.CLIENT_RESOURCES).registerReloadListener(
                new SimpleSynchronousResourceReloadListener() {
                    @Override public Identifier getFabricId() {
                        return Identifier.of("waypointsplus", "text_shaders");
                    }
                    @Override public void reload(ResourceManager manager) {
                        WaypointTextShaders.reload(manager);
                        invalidate();
                    }
                });
        WorldRenderEvents.END_MAIN.register(WaypointHudRenderer::render);
    }

    static void invalidate() {
        LIFECYCLE.invalidate();
    }

    static void clearIfIdle() {
        LIFECYCLE.clearIfIdle(CLEAR_CACHE);
    }

    private static void clearCache() {
        PLAN.clear();
    }

    private static void render(WorldRenderContext context) {
        if (WaypointVisibility.hidden() || !LIFECYCLE.beginFrame(CLEAR_CACHE)) return;
        try {
            renderFrame(context);
        } finally {
            LIFECYCLE.endFrame();
        }
    }

    private static void renderFrame(WorldRenderContext context) {
        MinecraftClient client = MinecraftClient.getInstance();
        MatrixStack matrices = context.matrices();
        if (client.player == null || client.world == null || matrices == null) return;
        WaypointConfigStore store = WaypointsPlusClient.config();
        WaypointSettings settings = store.settings();
        if (!settings.enabled) return;
        String dimension = client.world.getRegistryKey().getValue().toString();
        String serverKey = ServerScope.current();
        String profile = store.activeProfile(serverKey);
        PLAN.prepare(store, serverKey, profile, dimension, settings.crossDimensionWaypoints);
        if (PLAN.waypoints.isEmpty()) return;
        Camera camera = context.gameRenderer().getCamera();
        Vec3d cameraPos = camera.getCameraPos();
        OrderedRenderCommandQueue buffers = context.commandQueue();
        int bottomY = settings.laserEnabled ? client.world.getBottomY() : 0;
        int topY = settings.laserEnabled ? bottomY + client.world.getHeight() : 0;
        LaserVisibility laserView = settings.laserEnabled
                ? LaserVisibility.fromCamera(camera.getYaw(), camera.getPitch(), cameraPos.x, cameraPos.y, cameraPos.z,
                        bottomY, topY) : null;
        if (laserView != null) {
            for (PreparedWaypoint prepared : PLAN.waypoints) {
                DisplayTarget target = prepared.target;
                if (laserView.isPotentiallyVisible(target.x, target.z)) {
                    drawLaser(matrices, buffers, cameraPos, target,
                            prepared.label.marker(settings.markerArgb), bottomY, topY);
                }
            }
        }
        float fov = client.gameRenderer.getFov(camera, client.getRenderTickCounter().getTickProgress(true), true);
        PLAN.projection.begin(client.gameRenderer.getBasicProjectionMatrix(fov), RenderSystem.getModelViewMatrix(),
                client.getWindow().getScaledWidth(), client.getWindow().getScaledHeight());
        int maxStackIcons = PLAN.layout(settings, matrices.peek().getPositionMatrix(), camera.getRotation(), false,
                cameraPos.x, cameraPos.y, cameraPos.z,
                client.player.getX(), client.player.getY(), client.player.getZ());
        TEXT_SHADERS.beginFrame();
        var panelQueue = buffers.getBatchingQueue(WaypointIconStack.PANEL_ORDER);
        var textQueue = buffers.getBatchingQueue(WaypointIconStack.TEXT_ORDER);
        for (PreparedWaypoint prepared : PLAN.classic) prepared.label.drawPanel(panelQueue);
        for (PresetBatch batch : PLAN.presets.values()) {
            for (PreparedWaypoint prepared : batch.visible) prepared.renderLabel().drawPanel(panelQueue);
        }

        for (PresetBatch batch : PLAN.presets.values()) {
            if (batch.preset.icon && !batch.iconPrepared && (!batch.visible.isEmpty() || batch.stackNeeded)) {
                batch.iconPrepared = true;
                batch.icon = new WaypointPresetIcon(batch.preset);
                break;
            }
        }
        for (PreparedWaypoint prepared : PLAN.classic) prepared.label.drawText(client.textRenderer, TEXT_SHADERS, textQueue);
        for (PresetBatch batch : PLAN.presets.values()) {
            for (PreparedWaypoint prepared : batch.visible) prepared.renderLabel().drawText(client.textRenderer, TEXT_SHADERS, textQueue);
        }

        for (int rank = maxStackIcons - 1; rank > 0; rank--) {
            RenderCommandQueue icons = null;
            for (SmartStack stack : PLAN.stacks) {
                if (rank >= stack.icons.size()) continue;
                WaypointPresetIcon icon = stack.icons.get(rank).batch.icon;
                if (icon == null) continue;
                if (icons == null) icons = buffers.getBatchingQueue(WaypointIconStack.drawOrder(rank));
                WaypointLabel label = stack.representative.renderLabel();
                float scale = stack.representative.iconScale();
                float offset = WaypointIconStack.offset(rank, scale);
                icon.draw(label.matrix, icons, label.iconX() + offset, label.iconY() - offset, scale);
            }
        }
        RenderCommandQueue icons = null;
        for (PresetBatch batch : PLAN.presets.values()) {
            if (batch.icon == null || batch.visible.isEmpty()) continue;
            if (icons == null) icons = buffers.getBatchingQueue(WaypointIconStack.drawOrder(0));
            for (PreparedWaypoint prepared : batch.visible) {
                WaypointLabel label = prepared.renderLabel();
                batch.icon.draw(label.matrix, icons, label.iconX(), label.iconY(), prepared.iconScale());
            }
        }

    }

    private static void drawLaser(MatrixStack matrices, OrderedRenderCommandQueue queue,
                                  Vec3d cameraPos, DisplayTarget target, int waypointColor, int bottomY, int topY) {
        int color = 0xB0000000 | (waypointColor & 0x00FFFFFF);
        float bottom = (float)(bottomY - cameraPos.y);
        float top = (float)(topY - cameraPos.y);
        float halfWidth = LaserVisibility.HALF_WIDTH;
        matrices.push();
        matrices.translate(target.x - cameraPos.x, 0.0, target.z - cameraPos.z);
        queue.getBatchingQueue(0).submitCustom(matrices, RenderLayer.getDebugQuads(), (entry, vertices) -> {
            Matrix4f matrix = entry.getPositionMatrix();
            vertices.vertex(matrix, -halfWidth, bottom, 0).color(color);
            vertices.vertex(matrix, -halfWidth, top, 0).color(color);
            vertices.vertex(matrix, halfWidth, top, 0).color(color);
            vertices.vertex(matrix, halfWidth, bottom, 0).color(color);
            vertices.vertex(matrix, 0, bottom, -halfWidth).color(color);
            vertices.vertex(matrix, 0, top, -halfWidth).color(color);
            vertices.vertex(matrix, 0, top, halfWidth).color(color);
            vertices.vertex(matrix, 0, bottom, halfWidth).color(color);
        });
        matrices.pop();
    }
}
