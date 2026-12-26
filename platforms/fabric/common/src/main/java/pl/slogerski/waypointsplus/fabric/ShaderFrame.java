package pl.slogerski.waypointsplus.fabric;

import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import pl.slogerski.waypointsplus.core.WaypointRenderLifecycle;

import java.util.function.Supplier;

public final class ShaderFrame {
    interface ProjectionScope { void render(Matrix4f projection, Matrix4f view, Runnable draw); }

    private static final Matrix4f PROJECTION = new Matrix4f(), VIEW = new Matrix4f();
    private static final Matrix4f WORLD_PROJECTION = new Matrix4f();
    private static boolean capturedProjection;
    private static Object world;
    private static Supplier<?> currentWorld;
    private static ProjectionScope scope;
    private static WaypointRenderLifecycle lifecycle;
    private static Runnable cleanup, lasers, markers;

    private ShaderFrame() { }

    public static Matrix4f captureWorldProjection(Matrix4f projection) {
        if (IrisSupport.active()) {
            WORLD_PROJECTION.set(projection);
            capturedProjection = true;
        }
        return projection;
    }

    static Matrix4f worldProjection(Matrix4f fallback) {
        return capturedProjection ? WORLD_PROJECTION : fallback;
    }

    static void defer(Object level, Supplier<?> current, Matrix4fc projection, Matrix4fc view,
                      ProjectionScope projectionScope, WaypointRenderLifecycle renderLifecycle, Runnable clear,
                      Runnable drawLasers, Runnable drawMarkers) {
        world = level;
        currentWorld = current;
        PROJECTION.set(projection);
        VIEW.set(view);
        scope = projectionScope;
        lifecycle = renderLifecycle;
        cleanup = clear;
        lasers = drawLasers;
        markers = drawMarkers;
    }

    public static void clear() {
        capturedProjection = false;
        if (world == null) return;
        world = null;
        currentWorld = null;
        scope = null;
        lifecycle = null;
        cleanup = lasers = markers = null;
    }

    public static void renderLasers() {
        Runnable draw = lasers;
        lasers = null;
        render(draw);
    }

    public static void renderMarkers() {
        try { render(markers); }
        finally { clear(); }
    }

    private static void render(Runnable draw) {
        if (draw == null || world == null || world != currentWorld.get() || WaypointVisibility.hidden()
                || !WaypointsPlusClient.config().settings().enabled) return;
        WaypointRenderLifecycle active = lifecycle;
        if (!active.beginFrame(cleanup)) return;
        try {
            if (world != null) scope.render(PROJECTION, VIEW, draw);
        } catch (RuntimeException | LinkageError failure) {
            clear();
            IrisSupport.renderFailure(failure);
        } finally {
            active.endFrame();
        }
    }
}
