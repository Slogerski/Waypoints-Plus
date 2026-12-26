package pl.slogerski.waypointsplus.fabric;

import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.resource.ResourceManager;
import net.minecraft.resource.ResourceType;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import pl.slogerski.waypointsplus.core.LaserVisibility;
import pl.slogerski.waypointsplus.core.WaypointIconStack;
import pl.slogerski.waypointsplus.core.WaypointRenderLifecycle;
import pl.slogerski.waypointsplus.fabric.WaypointRenderPlan.DisplayTarget;
import pl.slogerski.waypointsplus.fabric.WaypointRenderPlan.PreparedWaypoint;
import pl.slogerski.waypointsplus.fabric.WaypointRenderPlan.PresetBatch;
import pl.slogerski.waypointsplus.fabric.WaypointRenderPlan.SmartStack;

import java.util.ArrayList;
import java.util.List;

final class WaypointHudRenderer {

    private static final Matrix4f PROJECTION_COPY = new Matrix4f();
    private static final List<PreparedWaypoint> LASERS = new ArrayList<>();
    private static final WaypointRenderPlan PLAN = new WaypointRenderPlan(
            (label, settings, distance) -> label.update(MinecraftClient.getInstance().textRenderer, settings, distance));
    private static final WaypointRenderLifecycle LIFECYCLE = new WaypointRenderLifecycle();
    private static final Runnable CLEAR_CACHE = WaypointHudRenderer::clearCache;

    private WaypointHudRenderer() { }

    static void register() {
        IrisSupport.initialize();
        OptifineSupport.initialize(net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("optifabric"));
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
        LASERS.clear();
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
        boolean optifine = OptifineSupport.active();
        boolean shaders = optifine || IrisSupport.active();
        if (shaders && (optifine ? OptifineSupport.shadowPass() : IrisSupport.shadowPass())) return;
        Camera camera = context.camera();
        Vec3d cameraPos = camera.getPos();
        VertexConsumerProvider.Immediate buffers = client.getBufferBuilders().getEntityVertexConsumers();
        int bottomY = settings.laserEnabled ? client.world.getBottomY() : 0;
        int topY = settings.laserEnabled ? bottomY + client.world.getHeight() : 0;
        LaserVisibility laserView = settings.laserEnabled
                ? LaserVisibility.fromCamera(camera.getYaw(), camera.getPitch(), cameraPos.x, cameraPos.y, cameraPos.z,
                        bottomY, topY) : null;
        LASERS.clear();
        if (!shaders && laserView != null) {
            for (PreparedWaypoint prepared : PLAN.waypoints) {
                DisplayTarget target = prepared.target;
                if (laserView.isPotentiallyVisible(target.x, target.z)) {
                    LASERS.add(prepared);
                }
            }
        }
        PLAN.projection.begin(PROJECTION_COPY.set(PresetMatrices.read(context.projectionMatrix())), PresetMatrices.read(RenderSystem.getModelViewMatrix()),
                client.getWindow().getScaledWidth(), client.getWindow().getScaledHeight());
        int maxStackIcons = PLAN.layout(settings, PresetMatrices.read(matrices.peek().getPositionMatrix()), PresetMatrices.rotation(camera.getRotation()), true,
                cameraPos.x, cameraPos.y, cameraPos.z,
                client.player.getX(), client.player.getY(), client.player.getZ());
        if (!LASERS.isEmpty()) drawLasers(matrices, cameraPos, LASERS, settings, bottomY, topY);
        boolean overlay = shaders && settings.shaderMode != WaypointSettings.ShaderMode.INTEGRATED;
        if (overlay) {
            if (optifine) ShaderBeams.draw(PLAN, matrices, buffers, cameraPos, laserView, settings, bottomY, topY, false);
            Runnable deferredLasers = null;
            if (!optifine && laserView != null) {
                MatrixStack beamMatrices = new MatrixStack();
                beamMatrices.peek().getPositionMatrix().load(matrices.peek().getPositionMatrix());
                deferredLasers = () -> ShaderBeams.draw(PLAN, beamMatrices, buffers, cameraPos, laserView, settings, bottomY, topY, true);
            }
            ShaderFrame.defer(client.world, () -> client.world,
                    PROJECTION_COPY, PresetMatrices.read(RenderSystem.getModelViewMatrix()),
                    ShaderProjection::render, LIFECYCLE, CLEAR_CACHE,
                    deferredLasers,
                    () -> renderLabels(client, buffers, maxStackIcons, settings, true));
            return;
        }
        if (shaders) ShaderBeams.draw(PLAN, matrices, buffers, cameraPos, laserView, settings, bottomY, topY, false);
        renderLabels(client, buffers, maxStackIcons, settings, shaders);
    }

    private static void renderLabels(MinecraftClient client, VertexConsumerProvider.Immediate buffers, int maxStackIcons,
                                     WaypointSettings settings, boolean shaders) {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        RenderSystem.setShaderColor(1, 1, 1, 1);
        BufferBuilder panels = Tessellator.getInstance().getBuffer();
        panels.begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_COLOR);
        if (shaders) ShaderGlow.draw(PLAN, settings, (label, color, radius) -> WaypointGlow.marker(panels, label, color, radius));
        for (PreparedWaypoint prepared : PLAN.classic) prepared.renderLabel().drawPanel(panels);
        for (PresetBatch batch : PLAN.presets.values()) {
            for (PreparedWaypoint prepared : batch.visible) prepared.renderLabel().drawPanel(panels);
        }
        Tessellator.getInstance().draw();
        VertexConsumerProvider textBuffers = buffers;
        for (PresetBatch batch : PLAN.presets.values()) {
            if (batch.preset.icon && !batch.iconPrepared && (!batch.visible.isEmpty() || batch.stackNeeded)) {
                batch.iconPrepared = true;
                batch.icon = new WaypointPresetIcon(batch.preset);
                break;
            }
        }
        for (PreparedWaypoint prepared : PLAN.classic) prepared.renderLabel().drawText(client.textRenderer, textBuffers);
        for (PresetBatch batch : PLAN.presets.values()) {
            for (PreparedWaypoint prepared : batch.visible) prepared.renderLabel().drawText(client.textRenderer, textBuffers);
        }
        buffers.draw();

        for (int rank = maxStackIcons - 1; rank > 0; rank--) {
            boolean drawn = false;
            for (SmartStack stack : PLAN.stacks) {
                if (rank >= stack.icons.size()) continue;
                WaypointPresetIcon icon = stack.icons.get(rank).batch.icon;
                if (icon == null) continue;
                WaypointLabel label = stack.representative.renderLabel();
                float scale = stack.representative.iconScale();
                float offset = WaypointIconStack.offset(rank, scale);
                icon.draw(label.matrix, textBuffers, label.iconX() + offset, label.iconY() - offset, scale);
                drawn = true;
            }
            if (drawn) buffers.draw();
        }
        boolean drawn = false;
        for (PresetBatch batch : PLAN.presets.values()) {
            if (batch.icon == null || batch.visible.isEmpty()) continue;
            drawn = true;
            for (PreparedWaypoint prepared : batch.visible) {
                WaypointLabel label = prepared.renderLabel();
                batch.icon.draw(label.matrix, textBuffers, label.iconX(), label.iconY(), prepared.iconScale());
            }
        }
        if (drawn) buffers.draw();
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
        RenderSystem.disableBlend();
    }

    private static void drawLasers(MatrixStack matrices, Vec3d cameraPos,
                                   List<PreparedWaypoint> waypoints, WaypointSettings settings,
                                   int bottomY, int topY) {
        float bottom = (float)(bottomY - cameraPos.y);
        float top = (float)(topY - cameraPos.y);
        float halfWidth = LaserVisibility.HALF_WIDTH;
        RenderSystem.enableDepthTest();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
        BufferBuilder vertices = Tessellator.getInstance().getBuffer();
        vertices.begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_COLOR);
        for (PreparedWaypoint prepared : waypoints) {
            int marker = prepared.label.marker(settings.markerArgb);
            int color = 0xB0000000 | (marker & 0x00FFFFFF);
            DisplayTarget target = prepared.target;
            matrices.push();
            matrices.translate(target.x - cameraPos.x, 0.0, target.z - cameraPos.z);
            net.minecraft.util.math.Matrix4f matrix = matrices.peek().getPositionMatrix();
            quad(vertices, matrix, -halfWidth, bottom, halfWidth, top, 0.0f, color);
            verticalQuad(vertices, matrix, bottom, top, halfWidth, color);
            matrices.pop();
        }
        Tessellator.getInstance().draw();
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.disableBlend();
    }

    private static void quad(BufferBuilder vertices, net.minecraft.util.math.Matrix4f matrix, float left, float top,
                             float right, float bottom, float z, int color) {
        vertices.vertex(matrix, left, top, z).color(color).next();
        vertices.vertex(matrix, left, bottom, z).color(color).next();
        vertices.vertex(matrix, right, bottom, z).color(color).next();
        vertices.vertex(matrix, right, top, z).color(color).next();
    }

    private static void verticalQuad(BufferBuilder vertices, net.minecraft.util.math.Matrix4f matrix,
                                     float bottom, float top, float halfWidth, int color) {
        vertices.vertex(matrix, 0, bottom, -halfWidth).color(color).next();
        vertices.vertex(matrix, 0, top, -halfWidth).color(color).next();
        vertices.vertex(matrix, 0, top, halfWidth).color(color).next();
        vertices.vertex(matrix, 0, bottom, halfWidth).color(color).next();
    }
}
