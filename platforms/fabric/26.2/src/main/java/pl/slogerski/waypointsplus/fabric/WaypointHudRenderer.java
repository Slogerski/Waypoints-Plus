package pl.slogerski.waypointsplus.fabric;

import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.PackType;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import net.minecraft.client.renderer.SubmitNodeCollector;
import pl.slogerski.waypointsplus.core.LaserVisibility;
import pl.slogerski.waypointsplus.core.WaypointIconStack;
import pl.slogerski.waypointsplus.core.WaypointRenderLifecycle;
import pl.slogerski.waypointsplus.fabric.WaypointRenderPlan.DisplayTarget;
import pl.slogerski.waypointsplus.fabric.WaypointRenderPlan.PreparedWaypoint;
import pl.slogerski.waypointsplus.fabric.WaypointRenderPlan.PresetBatch;
import pl.slogerski.waypointsplus.fabric.WaypointRenderPlan.SmartStack;

final class WaypointHudRenderer {
    private static final Matrix4f VIEW_PROJECTION = new Matrix4f();
    private static final Matrix4f IDENTITY = new Matrix4f();
    private static final WaypointRenderPlan PLAN = new WaypointRenderPlan(
            (label, settings, distance) -> label.update(Minecraft.getInstance().font, settings, distance));
    private static final WaypointRenderLifecycle LIFECYCLE = new WaypointRenderLifecycle();
    private static final Runnable CLEAR_CACHE = WaypointHudRenderer::clearCache;
    private static RenderMode renderMode = RenderMode.PHASED;

    static boolean phased() { return renderMode == RenderMode.PHASED; }

    private enum RenderMode { DIRECT, PHASED }

    private WaypointHudRenderer() { }

    static void register() {
        IrisSupport.initialize();
        ShaderProjection.initialize();
        ResourceManagerHelper.get(PackType.CLIENT_RESOURCES).registerReloadListener(
                new SimpleSynchronousResourceReloadListener() {
                    @Override public Identifier getFabricId() {
                        return Identifier.fromNamespaceAndPath("waypointsplus", "text_shaders");
                    }
                    @Override public void onResourceManagerReload(ResourceManager manager) {
                        invalidate();
                    }
                });
        LevelRenderEvents.COLLECT_SUBMITS.register(WaypointHudRenderer::render);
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
    }

    private static void render(LevelRenderContext context) {
        if (WaypointVisibility.hidden() || !LIFECYCLE.beginFrame(CLEAR_CACHE)) return;
        try {
            renderFrame(context);
        } finally {
            LIFECYCLE.endFrame();
        }
    }

    private static void renderFrame(LevelRenderContext context) {
        Minecraft minecraft = Minecraft.getInstance();
        PoseStack matrices = context.poseStack();
        if (minecraft.player == null || minecraft.level == null || matrices == null) return;
        WaypointConfigStore store = WaypointsPlusClient.config();
        WaypointSettings settings = store.settings();
        if (!settings.enabled) return;
        String dimension = minecraft.level.dimension().identifier().toString();
        String serverKey = ServerScope.current();
        String profile = store.activeProfile(serverKey);
        PLAN.prepare(store, serverKey, profile, dimension, settings.crossDimensionWaypoints);
        if (PLAN.waypoints.isEmpty()) return;
        boolean shaders = IrisSupport.active();
        if (shaders && IrisSupport.shadowPass()) return;
        Camera camera = context.gameRenderer().mainCamera();
        Vec3 cameraPos = camera.position();
        net.minecraft.client.renderer.SubmitNodeCollector buffers = context.submitNodeCollector();
        int bottomY = settings.laserEnabled ? minecraft.level.getMinY() : 0;
        int topY = settings.laserEnabled ? bottomY + minecraft.level.getHeight() : 0;
        LaserVisibility laserView = settings.laserEnabled
                ? LaserVisibility.fromCamera(camera.yRot(), camera.xRot(), cameraPos.x, cameraPos.y, cameraPos.z,
                        bottomY, topY) : null;
        if (!shaders && laserView != null) {
            for (PreparedWaypoint prepared : PLAN.waypoints) {
                DisplayTarget target = prepared.target;
                if (laserView.isPotentiallyVisible(target.x, target.z)) {
                    drawLaser(matrices, buffers, cameraPos, target,
                            prepared.label.marker(settings.markerArgb), bottomY, topY);
                }
            }
        }
        PLAN.projection.begin(camera.getViewRotationProjectionMatrix(VIEW_PROJECTION.identity()), IDENTITY,
                minecraft.getWindow().getGuiScaledWidth(), minecraft.getWindow().getGuiScaledHeight());
        int maxStackIcons = PLAN.layout(settings, matrices.last().pose(), camera.rotation(), false,
                cameraPos.x, cameraPos.y, cameraPos.z,
                minecraft.player.getX(), minecraft.player.getY(), minecraft.player.getZ());
        if (shaders) ShaderNativeBeams.draw(PLAN, matrices, buffers, cameraPos, laserView, settings, bottomY, topY);
        if (shaders && settings.shaderMode != WaypointSettings.ShaderMode.INTEGRATED) {
            var cameraState = context.gameRenderer().gameRenderState().levelRenderState.cameraRenderState;
            ShaderFrame.defer(minecraft.level, () -> minecraft.level, cameraState.projectionMatrix, cameraState.viewRotationMatrix,
                    ShaderProjection::render, LIFECYCLE, CLEAR_CACHE,
                    null,
                    () -> ShaderNativeQueue.render(minecraft, queue -> drawMarkers(minecraft, queue, settings, maxStackIcons, true)));
            return;
        }
        drawMarkers(minecraft, buffers, settings, maxStackIcons, shaders);
    }

    private static void drawMarkers(Minecraft minecraft, SubmitNodeCollector buffers, WaypointSettings settings,
                                    int maxStackIcons, boolean shaders) {
        if (shaders && settings.waypointGlow && settings.glowIntensity > 0) {
            var glowQueue = buffers.order(0);
            var layer = RenderTypes.textSeeThrough(ShaderNativeBeams.WHITE);
            ShaderGlow.draw(PLAN, settings, (label, color, radius) -> {
                PoseStack pose = new PoseStack();
                pose.last().pose().set(label.matrix);
                ShaderGlow.Shape shape = ShaderGlow.shape(label);
                if (phased()) glowQueue.submitCustom(net.fabricmc.fabric.api.client.rendering.v1.SubmitRenderPhases.ALWAYS_ON_TOP,
                        new net.minecraft.client.renderer.feature.CustomFeatureRenderer.Submit(pose.last().copy(), layer,
                                (entry, vertices) -> WaypointGlow.marker(vertices, entry.pose(), shape, color, radius)));
                else glowQueue.submitCustomGeometry(pose, layer, (entry, vertices) -> WaypointGlow.marker(vertices, entry.pose(), shape, color, radius));
            });
        }
        var panelQueue = buffers.order(WaypointIconStack.PANEL_ORDER);
        var textQueue = buffers.order(WaypointIconStack.TEXT_ORDER);
        for (PreparedWaypoint prepared : PLAN.classic) prepared.renderLabel().drawPanel(panelQueue);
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
        for (PreparedWaypoint prepared : PLAN.classic) prepared.renderLabel().drawText(minecraft.font, textQueue);
        for (PresetBatch batch : PLAN.presets.values()) {
            for (PreparedWaypoint prepared : batch.visible) prepared.renderLabel().drawText(minecraft.font, textQueue);
        }

        for (int rank = maxStackIcons - 1; rank > 0; rank--) {
            net.minecraft.client.renderer.OrderedSubmitNodeCollector icons = null;
            for (SmartStack stack : PLAN.stacks) {
                if (rank >= stack.icons.size()) continue;
                WaypointPresetIcon icon = stack.icons.get(rank).batch.icon;
                if (icon == null) continue;
                if (icons == null) icons = buffers.order(WaypointIconStack.drawOrder(rank));
                WaypointLabel label = stack.representative.renderLabel();
                float scale = stack.representative.iconScale();
                float offset = WaypointIconStack.offset(rank, scale);
                icon.draw(label.matrix, icons, label.iconX() + offset, label.iconY() - offset, scale);
            }
        }
        net.minecraft.client.renderer.OrderedSubmitNodeCollector icons = null;
        for (PresetBatch batch : PLAN.presets.values()) {
            if (batch.icon == null || batch.visible.isEmpty()) continue;
            if (icons == null) icons = buffers.order(WaypointIconStack.drawOrder(0));
            for (PreparedWaypoint prepared : batch.visible) {
                WaypointLabel label = prepared.renderLabel();
                batch.icon.draw(label.matrix, icons, label.iconX(), label.iconY(), prepared.iconScale());
            }
        }

    }

    private static void drawLaser(PoseStack pose, SubmitNodeCollector submits, Vec3 cameraPos,
                                  DisplayTarget target, int waypointColor, int bottomY, int topY) {
        int color = 0xB0000000 | (waypointColor & 0x00FFFFFF);
        float bottom = (float)(bottomY - cameraPos.y);
        float top = (float)(topY - cameraPos.y);
        float halfWidth = LaserVisibility.HALF_WIDTH;

        pose.pushPose();
        pose.translate(target.x - cameraPos.x, 0.0, target.z - cameraPos.z);
        submits.order(0).submitCustomGeometry(pose, RenderTypes.debugQuads(), (entry, vertices) -> {
            Matrix4fc matrix = entry.pose();
            vertices.addVertex(matrix, -halfWidth, bottom, 0).setColor(color);
            vertices.addVertex(matrix, -halfWidth, top, 0).setColor(color);
            vertices.addVertex(matrix, halfWidth, top, 0).setColor(color);
            vertices.addVertex(matrix, halfWidth, bottom, 0).setColor(color);
            vertices.addVertex(matrix, 0, bottom, -halfWidth).setColor(color);
            vertices.addVertex(matrix, 0, top, -halfWidth).setColor(color);
            vertices.addVertex(matrix, 0, top, halfWidth).setColor(color);
            vertices.addVertex(matrix, 0, bottom, halfWidth).setColor(color);
        });
        pose.popPose();
    }
}
