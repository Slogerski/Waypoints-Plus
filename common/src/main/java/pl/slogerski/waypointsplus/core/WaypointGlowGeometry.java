package pl.slogerski.waypointsplus.core;

public final class WaypointGlowGeometry {
    private WaypointGlowGeometry() { }

    public static int color(int marker, int intensity) {
        return ((marker >>> 24) * intensity / 100 << 24) | (marker & 0xFFFFFF);
    }

    @FunctionalInterface public interface ColorVertex<V, M> {
        void vertex(V out, M matrix, float x, float y, float z, int color);
    }

    @FunctionalInterface public interface BeamVertex<V, M> {
        void vertex(V out, M matrix, float x, float y, float z, int color, float u, float v, float nx, float nz);
    }

    public static <V, M> void ring(V out, M m, float l, float t, float r, float b, float radius, int color, int outer, ColorVertex<V, M> emit) {
        quad(out, m, l, t, r, t, r + radius, t - radius, l - radius, t - radius, color, outer, emit);
        quad(out, m, r, t, r, b, r + radius, b + radius, r + radius, t - radius, color, outer, emit);
        quad(out, m, r, b, l, b, l - radius, b + radius, r + radius, b + radius, color, outer, emit);
        quad(out, m, l, b, l, t, l - radius, t - radius, l - radius, b + radius, color, outer, emit);
    }

    public static <V, M> void roundedRing(V out, M m, float l, float t, float r, float b,
                            float radius, int color, int outer, ColorVertex<V, M> emit) {
        float c = Math.min(3, Math.min(r - l, b - t) / 2);
        float d = c - radius * 0.41421356f;
        quad(out, m, l + c, t, r - c, t, r - d, t - radius, l + d, t - radius, color, outer, emit);
        quad(out, m, r - c, t, r, t + c, r + radius, t + d, r - d, t - radius, color, outer, emit);
        quad(out, m, r, t + c, r, b - c, r + radius, b - d, r + radius, t + d, color, outer, emit);
        quad(out, m, r, b - c, r - c, b, r - d, b + radius, r + radius, b - d, color, outer, emit);
        quad(out, m, r - c, b, l + c, b, l + d, b + radius, r - d, b + radius, color, outer, emit);
        quad(out, m, l + c, b, l, b - c, l - radius, b - d, l + d, b + radius, color, outer, emit);
        quad(out, m, l, b - c, l, t + c, l - radius, t + d, l - radius, b - d, color, outer, emit);
        quad(out, m, l, t + c, l + c, t, l + d, t - radius, l - radius, t + d, color, outer, emit);
    }

    private static <V, M> void quad(V out, M m, float x0, float y0, float x1, float y1,
                             float x2, float y2, float x3, float y3, int inner, int outer, ColorVertex<V, M> emit) {
        emit.vertex(out, m, x0, y0, 0, inner);
        emit.vertex(out, m, x1, y1, 0, inner);
        emit.vertex(out, m, x2, y2, 0, outer);
        emit.vertex(out, m, x3, y3, 0, outer);
    }

    public static <V, M> void beam(V out, M m, float bottom, float top, int color, double dx, double dz, BeamVertex<V, M> emit) {
        float h = LaserVisibility.HALF_WIDTH;
        beamQuad(out, m, bottom, top, -h, h, color, color, true, dz < 0, emit);
        beamQuad(out, m, bottom, top, -h, h, color, color, false, dx > 0, emit);
    }

    public static <V, M> void laser(V out, M m, float bottom, float top, int color, float radius, double dx, double dz, BeamVertex<V, M> emit) {
        float h = LaserVisibility.HALF_WIDTH, edge = h + radius * 0.02f;
        int outer = color & 0xFFFFFF;
        beamQuad(out, m, bottom, top, -edge, -h, outer, color, true, dz < 0, emit);
        beamQuad(out, m, bottom, top, h, edge, color, outer, true, dz < 0, emit);
        beamQuad(out, m, bottom, top, -edge, -h, outer, color, false, dx > 0, emit);
        beamQuad(out, m, bottom, top, h, edge, color, outer, false, dx > 0, emit);
    }

    private static <V, M> void beamQuad(V out, M m, float bottom, float top, float first, float last,
                                 int firstColor, int lastColor, boolean alongX, boolean reverse, BeamVertex<V, M> emit) {
        if (reverse) {
            float swap = first; first = last; last = swap;
            int swapColor = firstColor; firstColor = lastColor; lastColor = swapColor;
        }
        float normal = reverse ? -1 : 1;
        float nx = alongX ? 0 : normal, nz = alongX ? -normal : 0;
        emit.vertex(out, m, alongX ? first : 0, bottom, alongX ? 0 : first, firstColor, 0, 1, nx, nz);
        emit.vertex(out, m, alongX ? first : 0, top, alongX ? 0 : first, firstColor, 0, 0, nx, nz);
        emit.vertex(out, m, alongX ? last : 0, top, alongX ? 0 : last, lastColor, 1, 0, nx, nz);
        emit.vertex(out, m, alongX ? last : 0, bottom, alongX ? 0 : last, lastColor, 1, 1, nx, nz);
    }
}
