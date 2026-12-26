package pl.slogerski.waypointsplus.fabric;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.systems.ProjectionType;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.RawProjectionMatrix;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.BufferAllocator;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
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

public final class WaypointHudRenderer {
    private static final int LABEL_BUFFER_SIZE = 786432;
    private static final BufferAllocator PANEL_ALLOCATOR = new BufferAllocator(LABEL_BUFFER_SIZE);
    private static final BufferAllocator TEXT_ALLOCATOR = new BufferAllocator(LABEL_BUFFER_SIZE);
    private static final VertexConsumerProvider.Immediate PANEL_BUFFERS = VertexConsumerProvider.immediate(PANEL_ALLOCATOR);
    private static final VertexConsumerProvider.Immediate TEXT_BUFFERS = VertexConsumerProvider.immediate(TEXT_ALLOCATOR);
    private static final WaypointTextShaders TEXT_SHADERS = new WaypointTextShaders(TEXT_BUFFERS);
    private static final WaypointRenderPlan PLAN = new WaypointRenderPlan(
            (label, settings, distance) -> label.update(MinecraftClient.getInstance().textRenderer, settings, distance));
    private static final WaypointRenderLifecycle LIFECYCLE = new WaypointRenderLifecycle();
    private static final Runnable CLEAR_CACHE = WaypointHudRenderer::clearCache;
    private static final Matrix4f OVERLAY_PROJECTION = new Matrix4f();
    private static final Matrix4f OVERLAY_VIEW = new Matrix4f();
    private static final MatrixStack OVERLAY_BEAM_MATRICES = new MatrixStack();
    private static final VertexConsumerProvider OVERLAY_PANELS = layer -> PANEL_BUFFERS.getBuffer(WaypointShaderLayers.panel());
    private static final Identifier BEAM_TEXTURE = Identifier.ofVanilla("textures/misc/white.png");
    private static RawProjectionMatrix overlayProjection;
    private static ClientWorld overlayWorld;
    private static int overlayStackIcons;
    private static Vec3d overlayCamera;
    private static LaserVisibility overlayLaserView;
    private static int overlayBottomY, overlayTopY;

    private WaypointHudRenderer() { }

    static void register() {
        IrisSupport.initialize();
        if (IrisSupport.installed()) {
            WaypointShaderLayers.panel();
            WaypointShaderLayers.beam();
            ClientLifecycleEvents.CLIENT_STOPPING.register(client -> {
                if (overlayProjection != null) {
                    overlayProjection.close();
                    overlayProjection = null;
                }
            });
        }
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
        WorldRenderEvents.AFTER_TRANSLUCENT.register(WaypointHudRenderer::render);
    }

    static void invalidate() {
        LIFECYCLE.invalidate();
    }

    static void clearIfIdle() {
        LIFECYCLE.clearIfIdle(CLEAR_CACHE);
    }

    private static void clearCache() {
        overlayWorld = null;
        overlayLaserView = null;
        overlayCamera = null;
        PLAN.clear();
    }

    public static void beginWorld() {
        overlayWorld = null;
        overlayLaserView = null;
        overlayCamera = null;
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
        boolean shaders = IrisSupport.active();
        if (shaders && IrisSupport.shadowPass()) return;
        Camera camera = context.camera();
        Vec3d cameraPos = camera.getPos();
        int bottomY = settings.laserEnabled ? client.world.getBottomY() : 0;
        int topY = settings.laserEnabled ? bottomY + client.world.getHeight() : 0;
        LaserVisibility laserView = settings.laserEnabled
                ? LaserVisibility.fromCamera(camera.getYaw(), camera.getPitch(), cameraPos.x, cameraPos.y, cameraPos.z,
                        bottomY, topY) : null;
        PLAN.projection.begin(context.projectionMatrix(), RenderSystem.getModelViewMatrix(),
                client.getWindow().getScaledWidth(), client.getWindow().getScaledHeight());
        int maxStackIcons = PLAN.layout(settings, matrices.peek().getPositionMatrix(), camera.getRotation(), false,
                cameraPos.x, cameraPos.y, cameraPos.z,
                client.player.getX(), client.player.getY(), client.player.getZ());
        if (shaders && settings.shaderMode != WaypointSettings.ShaderMode.INTEGRATED) {
            OVERLAY_PROJECTION.set(context.projectionMatrix());
            OVERLAY_VIEW.set(RenderSystem.getModelViewMatrix());
            OVERLAY_BEAM_MATRICES.peek().getPositionMatrix().set(matrices.peek().getPositionMatrix());
            overlayCamera = cameraPos;
            overlayLaserView = laserView;
            overlayBottomY = bottomY;
            overlayTopY = topY;
            overlayStackIcons = maxStackIcons;
            overlayWorld = client.world;
            return;
        }
        if (shaders) {
            drawShaderLasers(matrices, settings, cameraPos, laserView, bottomY, topY, false);
        } else {
            drawLasers(client, matrices, settings, cameraPos, laserView, bottomY, topY);
        }
        drawMarkers(client, settings, maxStackIcons, shaders, false);
    }

    public static void renderOverlayLasers() {
        if (overlayLaserView != null) renderOverlay(true);
    }

    public static void renderOverlayMarkers() {
        renderOverlay(false);
    }

    private static void renderOverlay(boolean lasers) {
        ClientWorld world = overlayWorld;
        if (world == null) return;
        if (!lasers) overlayWorld = null;
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.world != world || client.player == null || WaypointVisibility.hidden()
                || !LIFECYCLE.beginFrame(CLEAR_CACHE)) return;
        try {
            if (PLAN.waypoints.isEmpty()) return;
            WaypointSettings settings = WaypointsPlusClient.config().settings();
            if (!settings.enabled) return;
            var previousProjection = RenderSystem.getProjectionMatrixBuffer();
            if (previousProjection == null) return;
            ProjectionType previousType = RenderSystem.getProjectionType();
            if (overlayProjection == null) overlayProjection = new RawProjectionMatrix("Waypoints Plus overlay");
            var view = RenderSystem.getModelViewStack();
            view.pushMatrix();
            try {
                view.set(OVERLAY_VIEW);
                RenderSystem.setProjectionMatrix(overlayProjection.set(OVERLAY_PROJECTION), ProjectionType.PERSPECTIVE);
                if (lasers) {
                    if (overlayLaserView != null) {
                        drawShaderLasers(OVERLAY_BEAM_MATRICES, settings, overlayCamera, overlayLaserView,
                                overlayBottomY, overlayTopY, true);
                        overlayLaserView = null;
                        overlayCamera = null;
                    }
                } else {
                    drawMarkers(client, settings, overlayStackIcons, true, true);
                }
            } finally {
                view.popMatrix();
                RenderSystem.setProjectionMatrix(previousProjection, previousType);
            }
        } finally {
            LIFECYCLE.endFrame();
        }
    }

    private static void drawLasers(MinecraftClient client, MatrixStack matrices, WaypointSettings settings,
                                   Vec3d cameraPos, LaserVisibility view, int bottomY, int topY) {
        if (view == null) return;
        VertexConsumerProvider.Immediate buffers = client.getBufferBuilders().getEntityVertexConsumers();
        RenderLayer beamLayer = RenderLayer.getDebugQuads();
        VertexConsumer vertices = null;
        for (PreparedWaypoint prepared : PLAN.waypoints) {
            DisplayTarget target = prepared.target;
            if (!view.isPotentiallyVisible(target.x, target.z)) continue;
            if (vertices == null) vertices = buffers.getBuffer(beamLayer);
            drawLaser(matrices, vertices, cameraPos, target, prepared.label.marker(settings.markerArgb), bottomY, topY);
        }
        if (vertices != null) buffers.draw(beamLayer);
    }

    private static void drawShaderLasers(MatrixStack matrices, WaypointSettings settings, Vec3d cameraPos,
                                         LaserVisibility view, int bottomY, int topY, boolean overlay) {
        if (view == null) return;
        boolean glow = settings.laserGlow && settings.glowIntensity > 0;
        RenderLayer beamLayer = overlay ? WaypointShaderLayers.beam() : RenderLayer.getBeaconBeam(BEAM_TEXTURE, false);
        drawShaderBeams(matrices, settings, cameraPos, view, bottomY, topY, beamLayer, true, overlay && glow);
        if (!overlay && glow) {
            drawShaderBeams(matrices, settings, cameraPos, view, bottomY, topY,
                    RenderLayer.getBeaconBeam(BEAM_TEXTURE, true), false, true);
        }
    }

    private static void drawShaderBeams(MatrixStack matrices, WaypointSettings settings, Vec3d cameraPos,
                                        LaserVisibility view, int bottomY, int topY, RenderLayer beamLayer,
                                        boolean beam, boolean glow) {
        double glowDistance = (double) settings.glowDistance * settings.glowDistance;
        float bottom = (float) (bottomY - cameraPos.y), top = (float) (topY - cameraPos.y);
        VertexConsumer vertices = null;
        for (PreparedWaypoint prepared : PLAN.waypoints) {
            DisplayTarget target = prepared.target;
            if (!view.isPotentiallyVisible(target.x, target.z)) continue;
            double dx = target.x - cameraPos.x, dz = target.z - cameraPos.z;
            int marker = prepared.label.marker(settings.markerArgb);
            int color = glow && dx * dx + dz * dz <= glowDistance ? WaypointGlow.color(marker, settings.glowIntensity) : 0;
            if (!beam && (color >>> 24) == 0) continue;
            if (vertices == null) vertices = PANEL_BUFFERS.getBuffer(beamLayer);
            matrices.push();
            matrices.translate(dx, 0, dz);
            Matrix4f matrix = matrices.peek().getPositionMatrix();
            if ((color >>> 24) != 0) {
                WaypointGlow.laser(vertices, matrix, bottom, top, color, settings.glowRadius, dx, dz);
            }
            if (beam) {
                WaypointGlow.beam(vertices, matrix, bottom, top, 0xB0000000 | (marker & 0xFFFFFF), dx, dz);
            }
            matrices.pop();
        }
        if (vertices != null) PANEL_BUFFERS.draw(beamLayer);
    }

    private static void drawMarkers(MinecraftClient client, WaypointSettings settings, int maxStackIcons,
                                    boolean shaders, boolean overlay) {
        if (shaders && settings.waypointGlow && settings.glowIntensity > 0) {
            drawGlow(settings, overlay);
        }
        VertexConsumerProvider panels = overlay ? OVERLAY_PANELS : PANEL_BUFFERS;
        for (PreparedWaypoint prepared : PLAN.classic) prepared.renderLabel().drawPanel(panels);
        for (PresetBatch batch : PLAN.presets.values()) {
            for (PreparedWaypoint prepared : batch.visible) prepared.renderLabel().drawPanel(panels);
        }
        PANEL_BUFFERS.draw();
        VertexConsumerProvider textBuffers = TEXT_SHADERS.current(overlay);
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
        TEXT_BUFFERS.draw();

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
            if (drawn) TEXT_BUFFERS.draw();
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
        if (drawn) TEXT_BUFFERS.draw();
    }

    private static void drawGlow(WaypointSettings settings, boolean overlay) {
        double limit = (double) settings.glowDistance * settings.glowDistance;
        RenderLayer layer = overlay ? WaypointShaderLayers.panel() : RenderLayer.getTextBackgroundSeeThrough();
        boolean drawn = false;
        for (PreparedWaypoint point : PLAN.classic) drawn |= drawGlow(point, settings, limit, layer);
        for (PresetBatch batch : PLAN.presets.values()) {
            for (PreparedWaypoint point : batch.visible) drawn |= drawGlow(point, settings, limit, layer);
        }
        if (drawn) PANEL_BUFFERS.draw();
    }

    private static boolean drawGlow(PreparedWaypoint point, WaypointSettings settings, double limit, RenderLayer layer) {
        PreparedWaypoint nearest = point.compact && point.stack != null ? point.stack.nearest : point;
        if (nearest == null || nearest.playerDistanceSquared > limit) return false;
        WaypointLabel label = point.renderLabel();
        int color = WaypointGlow.color(label.marker(settings.markerArgb), settings.glowIntensity);
        if ((color >>> 24) == 0 || !WaypointGlow.visible(label)) return false;
        WaypointGlow.marker(PANEL_BUFFERS.getBuffer(layer), label, color, settings.glowRadius);
        return true;
    }

    private static void drawLaser(MatrixStack matrices, VertexConsumer vertices, Vec3d cameraPos,
                                  DisplayTarget target, int waypointColor, int bottomY, int topY) {
        int color = 0xB0000000 | (waypointColor & 0x00FFFFFF);
        float bottom = (float) (bottomY - cameraPos.y), top = (float) (topY - cameraPos.y);
        float halfWidth = LaserVisibility.HALF_WIDTH;
        matrices.push();
        matrices.translate(target.x - cameraPos.x, 0.0, target.z - cameraPos.z);
        Matrix4f matrix = matrices.peek().getPositionMatrix();
        vertices.vertex(matrix, -halfWidth, bottom, 0).color(color);
        vertices.vertex(matrix, -halfWidth, top, 0).color(color);
        vertices.vertex(matrix, halfWidth, top, 0).color(color);
        vertices.vertex(matrix, halfWidth, bottom, 0).color(color);
        vertices.vertex(matrix, 0, bottom, -halfWidth).color(color);
        vertices.vertex(matrix, 0, top, -halfWidth).color(color);
        vertices.vertex(matrix, 0, top, halfWidth).color(color);
        vertices.vertex(matrix, 0, bottom, halfWidth).color(color);
        matrices.pop();
    }
}
