package pl.slogerski.waypointsplus.fabric;

import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.render.BufferBuilder;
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
    private static final int LABEL_BUFFER_SIZE = 786432;
    private static final VertexConsumerProvider.Immediate TEXT_BUFFERS = VertexConsumerProvider.immediate(new BufferBuilder(LABEL_BUFFER_SIZE));
    private static final boolean VULKAN_RENDERER = net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("vulkanmod");

    private static final WaypointRenderPlan PLAN = new WaypointRenderPlan(
            (label, settings, distance) -> label.update(MinecraftClient.getInstance().textRenderer, settings, distance));
    private static final WaypointRenderLifecycle LIFECYCLE = new WaypointRenderLifecycle();
    private static final Runnable CLEAR_CACHE = WaypointHudRenderer::clearCache;

    private WaypointHudRenderer() { }

    static void register() {
        IrisSupport.initialize();
        ResourceManagerHelper.get(ResourceType.CLIENT_RESOURCES).registerReloadListener(
                new SimpleSynchronousResourceReloadListener() {
                    @Override public Identifier getFabricId() {
                        return new Identifier("waypointsplus", "text_shaders");
                    }
                    @Override public void reload(ResourceManager manager) {

                        invalidate();
                    }
                });
        WorldRenderEvents.AFTER_TRANSLUCENT.register(WaypointHudRenderer::render);
    }

    static void invalidate() {
        LIFECYCLE.invalidate();
    }

    static void clearIfIdle() {
        LIFECYCLE.clearIfIdle(CLEAR_CACHE);
    }

    private static void clearCache() {
        ShaderFrame.clear();
        PLAN.clear();
        WaypointPresetIcon.clearLayers();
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
        MatrixStack matrices = context.matrixStack();
        if (client.player == null || client.world == null || matrices == null) return;
        WaypointConfigStore store = WaypointsPlusClient.config();
        WaypointSettings settings = store.settings();
        if (!settings.enabled) return;
        String dimension = client.world.getRegistryKey().getValue().toString();
        String serverKey = ServerScope.current();
        String profile = store.activeProfile(serverKey);
        PLAN.prepare(store, serverKey, profile, dimension, settings.crossDimensionWaypoints);
        if (PLAN.waypoints.isEmpty()) return;
        boolean shaders = !VULKAN_RENDERER && IrisSupport.active();
        if (shaders && IrisSupport.shadowPass()) return;
        Camera camera = context.camera();
        Vec3d cameraPos = camera.getPos();
        VertexConsumerProvider.Immediate buffers = client.getBufferBuilders().getEntityVertexConsumers();
        int bottomY = settings.laserEnabled ? client.world.getBottomY() : 0;
        int topY = settings.laserEnabled ? bottomY + client.world.getHeight() : 0;
        LaserVisibility laserView = settings.laserEnabled
                ? LaserVisibility.fromCamera(camera.getYaw(), camera.getPitch(), cameraPos.x, cameraPos.y, cameraPos.z,
                        bottomY, topY) : null;
        boolean hasLasers = false;
        if (!shaders && laserView != null) {
            for (PreparedWaypoint prepared : PLAN.waypoints) {
                DisplayTarget target = prepared.target;
                if (laserView.isPotentiallyVisible(target.x, target.z)) {
                    drawLaser(matrices, buffers, cameraPos, target,
                            prepared.label.marker(settings.markerArgb), bottomY, topY);
                    hasLasers = true;
                }
            }
        }
        PLAN.projection.begin(context.projectionMatrix(), RenderSystem.getModelViewMatrix(),
                client.getWindow().getScaledWidth(), client.getWindow().getScaledHeight());
        int maxStackIcons = PLAN.layout(settings, matrices.peek().getPositionMatrix(), camera.getRotation(), true,
                cameraPos.x, cameraPos.y, cameraPos.z,
                client.player.getX(), client.player.getY(), client.player.getZ());
        if (hasLasers) buffers.draw(RenderLayer.getDebugQuads());
        boolean overlay = shaders && settings.shaderMode != WaypointSettings.ShaderMode.INTEGRATED;
        if (overlay) {
            MatrixStack beamMatrices = new MatrixStack();
            beamMatrices.peek().getPositionMatrix().set(matrices.peek().getPositionMatrix());
            ShaderFrame.defer(client.world, () -> client.world,
                    context.projectionMatrix(), RenderSystem.getModelViewMatrix(),
                    ShaderProjection::render, LIFECYCLE, CLEAR_CACHE,
                    laserView == null ? null : () -> ShaderBeams.draw(PLAN, beamMatrices, buffers, cameraPos, laserView, settings, bottomY, topY, true),
                    () -> renderLabels(client, buffers, maxStackIcons, settings, true));
            return;
        }
        if (shaders) ShaderBeams.draw(PLAN, matrices, buffers, cameraPos, laserView, settings, bottomY, topY, false);
        renderLabels(client, buffers, maxStackIcons, settings, shaders);
    }

    private static void renderLabels(MinecraftClient client, VertexConsumerProvider.Immediate buffers, int maxStackIcons,
                                     WaypointSettings settings, boolean shaders) {
        boolean visible = !PLAN.classic.isEmpty();
        for (PresetBatch batch : PLAN.presets.values()) visible |= !batch.visible.isEmpty();
        if (!visible) return;
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        try {
            VertexConsumer panels;
            if (VULKAN_RENDERER) {
                panels = buffers.getBuffer(RenderLayer.getTextBackgroundSeeThrough());
            } else {
                RenderSystem.setShader(GameRenderer::getPositionColorProgram);
                RenderSystem.setShaderColor(1, 1, 1, 1);
                BufferBuilder builder = Tessellator.getInstance().getBuffer();
                builder.begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_COLOR);
                panels = builder;
            }
            if (shaders) ShaderGlow.draw(PLAN, settings, (label, color, radius) -> WaypointGlow.marker(panels, label, color, radius));
            for (PreparedWaypoint prepared : PLAN.classic) prepared.renderLabel().drawPanel(panels);
            for (PresetBatch batch : PLAN.presets.values()) {
                for (PreparedWaypoint prepared : batch.visible) prepared.renderLabel().drawPanel(panels);
            }
            if (VULKAN_RENDERER) buffers.draw(RenderLayer.getTextBackgroundSeeThrough());
            else Tessellator.getInstance().draw();
            VertexConsumerProvider.Immediate textTarget = VULKAN_RENDERER ? buffers : TEXT_BUFFERS;
            for (PresetBatch batch : PLAN.presets.values()) {
                if (batch.preset.icon && !batch.iconPrepared && (!batch.visible.isEmpty() || batch.stackNeeded)) {
                    batch.iconPrepared = true;
                    batch.icon = new WaypointPresetIcon(batch.preset);
                    break;
                }
            }
            for (PreparedWaypoint prepared : PLAN.classic) prepared.renderLabel().drawText(client.textRenderer, textTarget);
            for (PresetBatch batch : PLAN.presets.values()) {
                for (PreparedWaypoint prepared : batch.visible) prepared.renderLabel().drawText(client.textRenderer, textTarget);
            }
            textTarget.draw();

            for (int rank = maxStackIcons - 1; rank > 0; rank--) {
                boolean drawn = false;
                for (SmartStack stack : PLAN.stacks) {
                    if (rank >= stack.icons.size()) continue;
                    WaypointPresetIcon icon = stack.icons.get(rank).batch.icon;
                    if (icon == null) continue;
                    WaypointLabel label = stack.representative.renderLabel();
                    float scale = stack.representative.iconScale();
                    float offset = WaypointIconStack.offset(rank, scale);
                    icon.draw(label.matrix, textTarget, label.iconX() + offset, label.iconY() - offset, scale);
                    drawn = true;
                }
                if (drawn) textTarget.draw();
            }
            boolean drawn = false;
            for (PresetBatch batch : PLAN.presets.values()) {
                if (batch.icon == null || batch.visible.isEmpty()) continue;
                drawn = true;
                for (PreparedWaypoint prepared : batch.visible) {
                    WaypointLabel label = prepared.renderLabel();
                    batch.icon.draw(label.matrix, textTarget, label.iconX(), label.iconY(), prepared.iconScale());
                }
            }
            if (drawn) textTarget.draw();
        } finally {
            RenderSystem.enableCull();
            RenderSystem.depthMask(true);
            RenderSystem.enableDepthTest();
            RenderSystem.disableBlend();
        }
    }

    private static void drawLaser(MatrixStack matrices, VertexConsumerProvider buffers, Vec3d cameraPos,
                                  DisplayTarget target, int waypointColor, int bottomY, int topY) {
        int color = 0xB0000000 | (waypointColor & 0x00FFFFFF);
        float bottom = (float) (bottomY - cameraPos.y), top = (float) (topY - cameraPos.y);
        float halfWidth = LaserVisibility.HALF_WIDTH;
        matrices.push();
        matrices.translate(target.x - cameraPos.x, 0.0, target.z - cameraPos.z);
        Matrix4f matrix = matrices.peek().getPositionMatrix();
        VertexConsumer vertices = buffers.getBuffer(RenderLayer.getDebugQuads());
        vertices.vertex(matrix, -halfWidth, bottom, 0).color(color).next();
        vertices.vertex(matrix, -halfWidth, top, 0).color(color).next();
        vertices.vertex(matrix, halfWidth, top, 0).color(color).next();
        vertices.vertex(matrix, halfWidth, bottom, 0).color(color).next();
        vertices.vertex(matrix, 0, bottom, -halfWidth).color(color).next();
        vertices.vertex(matrix, 0, top, -halfWidth).color(color).next();
        vertices.vertex(matrix, 0, top, halfWidth).color(color).next();
        vertices.vertex(matrix, 0, bottom, halfWidth).color(color).next();
        matrices.pop();
    }
}
