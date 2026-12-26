package pl.slogerski.waypointsplus.fabric;

import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Quaternionf;
import org.joml.Quaternionfc;

final class WaypointProjection {
    private final Matrix4f viewProjection = new Matrix4f();
    private final Matrix4f axes = new Matrix4f();
    private final Matrix4f pose = new Matrix4f();
    private final Quaternionf rotation = new Quaternionf();
    private float halfWidth, halfHeight, signX;
    private int width, height;
    private boolean resized;
    float left, top, right, bottom;

    void begin(Matrix4fc projection, Matrix4fc modelView, int width, int height) {
        viewProjection.set(projection).mul(modelView);
        resized = this.width != width || this.height != height;
        this.width = width;
        this.height = height;
        halfWidth = width * 0.5f;
        halfHeight = height * 0.5f;
    }

    int width() { return width; }
    int height() { return height; }
    boolean resized() { return resized; }
    boolean containsCenter() {
        return left <= halfWidth && right >= halfWidth && top <= halfHeight && bottom >= halfHeight;
    }

    void billboards(Matrix4fc model, Quaternionfc camera, boolean flipX) {
        pose.set(model);
        rotation.set(camera);
        signX = flipX ? -1 : 1;
        viewProjection.mul(pose);
        axes.set(viewProjection).rotate(rotation).scale(signX, -1, 1);
    }

    void matrix(Matrix4f out, float x, float y, float z, float scale) {
        out.set(pose).translate(x, y, z).rotate(rotation).scale(signX * scale, -scale, scale);
    }

    boolean project(float x, float y, float z, float scale, float l, float t, float r, float b) {
        Matrix4f m = viewProjection;
        float w = m.m03() * x + m.m13() * y + m.m23() * z + m.m33();
        if (!(w > 0.001f)) return false;
        float cx = m.m00() * x + m.m10() * y + m.m20() * z + m.m30();
        float cy = m.m01() * x + m.m11() * y + m.m21() * z + m.m31();
        if (Math.abs(axes.m03()) + Math.abs(axes.m13()) < 1e-6f) {
            float unit = scale / w;
            float midX = (l + r) * 0.5f, midY = (t + b) * 0.5f;
            float dx = (r - l) * 0.5f, dy = (b - t) * 0.5f;
            float sx = (1 + cx / w + unit * (midX * axes.m00() + midY * axes.m10())) * halfWidth;
            float sy = (1 - cy / w - unit * (midX * axes.m01() + midY * axes.m11())) * halfHeight;
            float ex = (dx * Math.abs(axes.m00()) + dy * Math.abs(axes.m10())) * unit * halfWidth;
            float ey = (dx * Math.abs(axes.m01()) + dy * Math.abs(axes.m11())) * unit * halfHeight;
            left = sx - ex; right = sx + ex; top = sy - ey; bottom = sy + ey;
        } else {
            left = top = Float.POSITIVE_INFINITY;
            right = bottom = Float.NEGATIVE_INFINITY;
            for (int i = 0; i < 4; i++) {
                float u = ((i & 1) == 0 ? l : r) * scale, v = (i < 2 ? t : b) * scale;
                float depth = w + axes.m03() * u + axes.m13() * v;
                if (!(depth > 0.001f)) return false;
                float sx = (1 + (cx + axes.m00() * u + axes.m10() * v) / depth) * halfWidth;
                float sy = (1 - (cy + axes.m01() * u + axes.m11() * v) / depth) * halfHeight;
                left = Math.min(left, sx); top = Math.min(top, sy);
                right = Math.max(right, sx); bottom = Math.max(bottom, sy);
            }
        }
        return right > 0 && bottom > 0 && left < width && top < height && right > left && bottom > top;
    }
}
