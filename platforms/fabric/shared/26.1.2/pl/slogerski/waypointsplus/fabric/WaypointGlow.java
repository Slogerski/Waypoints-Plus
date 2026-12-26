package pl.slogerski.waypointsplus.fabric;

import com.mojang.blaze3d.vertex.VertexConsumer;
import org.joml.Matrix4fc;
import pl.slogerski.waypointsplus.core.WaypointGlowGeometry;

final class WaypointGlow {
    private WaypointGlow() { }

    static int color(int marker, int intensity) {
        return WaypointGlowGeometry.color(marker, intensity);
    }

    static boolean visible(WaypointLabel label) {
        return Float.isFinite(label.visualLeft()) && Float.isFinite(label.visualTop())
                && Float.isFinite(label.visualRight()) && Float.isFinite(label.visualBottom())
                && label.visualRight() > label.visualLeft() && label.visualBottom() > label.visualTop();
    }

    static void marker(VertexConsumer out, WaypointLabel label, int color, float radius) {
        boolean panel = label.visiblePanel();
        float l = panel ? label.panelLeft() : label.visualLeft(), t = panel ? label.panelTop() : label.visualTop();
        float r = panel ? label.panelRight() : label.visualRight(), b = panel ? label.panelBottom() : label.visualBottom();
        Matrix4fc m = label.matrix;
        int outer = color & 0xFFFFFF;
        if (panel && label.roundedPanel()) roundedRing(out, m, l, t, r, b, radius, color, outer);
        else ring(out, m, l, t, r, b, radius, color, outer);
    }

    static void marker(VertexConsumer out, Matrix4fc matrix, ShaderGlow.Shape shape, int color, float radius) {
        int outer = color & 0xFFFFFF;
        if (shape.rounded()) roundedRing(out, matrix, shape.left(), shape.top(), shape.right(), shape.bottom(), radius, color, outer);
        else ring(out, matrix, shape.left(), shape.top(), shape.right(), shape.bottom(), radius, color, outer);
    }

    static void ring(VertexConsumer out, Matrix4fc m, float l, float t, float r, float b, float radius, int color, int outer) {
        WaypointGlowGeometry.ring(out, m, l, t, r, b, radius, color, outer, WaypointGlow::vertex);
    }

    static void roundedRing(VertexConsumer out, Matrix4fc m, float l, float t, float r, float b, float radius, int color, int outer) {
        WaypointGlowGeometry.roundedRing(out, m, l, t, r, b, radius, color, outer, WaypointGlow::vertex);
    }

    static void beam(VertexConsumer out, Matrix4fc m, float bottom, float top, int color, double dx, double dz) {
        WaypointGlowGeometry.beam(out, m, bottom, top, color, dx, dz, WaypointGlow::beamVertex);
    }

    static void laser(VertexConsumer out, Matrix4fc m, float bottom, float top, int color, float radius, double dx, double dz) {
        WaypointGlowGeometry.laser(out, m, bottom, top, color, radius, dx, dz, WaypointGlow::beamVertex);
    }

    private static void beamVertex(VertexConsumer out, Matrix4fc matrix, float x, float y, float z, int color,
                                   float u, float v, float nx, float nz) {
        out.addVertex(matrix, x, y, z).setColor(color).setUv(u, v).setLight(0xF000F0).setNormal(nx, 0, nz);
    }

    private static void vertex(VertexConsumer out, Matrix4fc matrix, float x, float y, float z, int color) {
        out.addVertex(matrix, x, y, z).setColor(color).setUv(0.5f, 0.5f).setLight(0xF000F0);
    }
}
