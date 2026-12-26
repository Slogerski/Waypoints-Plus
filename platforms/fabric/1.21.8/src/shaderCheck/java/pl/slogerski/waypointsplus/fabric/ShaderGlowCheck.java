package pl.slogerski.waypointsplus.fabric;

import net.minecraft.client.render.VertexConsumer;
import org.joml.Matrix4f;

public final class ShaderGlowCheck {
    public static void main(String[] args) {
        require(!IrisSupport.active(), "Optional Iris API is not loaded by default");
        int color = WaypointGlow.color(0xC0C72424, 50);
        require(color == 0x60C72424 && WaypointGlow.color(0xFFC72424, 0) == 0x00C72424, "Glow color and opacity");
        Capture ring = new Capture();
        WaypointGlow.ring(ring, new Matrix4f(), -20, -8, 20, 8, 3, color, color & 0xFFFFFF);
        ring.check(4, 23, 11, 0, color);
        Capture rounded = new Capture();
        WaypointGlow.roundedRing(rounded, new Matrix4f(), -20, -8, 20, 8, 3, color, color & 0xFFFFFF);
        rounded.check(8, 23, 11, 0, color);
        require(!rounded.squareInnerCorner, "Rounded ring must leave the panel's corners cut");
        Capture laser = new Capture();
        WaypointGlow.laser(laser, new Matrix4f(), -64, 320, color, 3, 10, -10);
        laser.check(4, 0.115f, 320, 0.115f, color);
        require(laser.uvMask == 15, "Glow beam must supply all four UV corners");
        Capture beam = new Capture();
        WaypointGlow.beam(beam, new Matrix4f(), -64, 320, color, -10, 10);
        require(beam.vertices == 8 && beam.opaque == 8 && beam.transparent == 0, "Two beacon beam quads");
        require(beam.uvMask == 15, "Beam texture coordinates must span both axes");
    }

    private static void require(boolean valid, String message) {
        if (!valid) throw new AssertionError(message);
    }

    private static final class Capture implements VertexConsumer {
        private int vertices, opaque, transparent, lastColor, rgb = -1, uvMask;
        private float maxX, maxY, maxZ, lastX, lastY;
        private boolean squareInnerCorner;

        @Override public VertexConsumer vertex(float x, float y, float z) {
            require(Float.isFinite(x) && Float.isFinite(y) && Float.isFinite(z), "Finite glow coordinates");
            vertices++;
            lastX = x;
            lastY = y;
            maxX = Math.max(maxX, Math.abs(x));
            maxY = Math.max(maxY, Math.abs(y));
            maxZ = Math.max(maxZ, Math.abs(z));
            return this;
        }

        @Override public VertexConsumer color(int r, int g, int b, int a) {
            int current = (r << 16) | (g << 8) | b;
            if (rgb == -1) rgb = current;
            require(rgb == current, "Gradient must preserve its hue");
            if (a == 0) transparent++;
            else {
                opaque++; lastColor = (a << 24) | current;
                squareInnerCorner |= Math.abs(lastX) == 20 && Math.abs(lastY) == 8;
            }
            return this;
        }

        @Override public VertexConsumer color(int argb) {
            return color(argb >> 16 & 255, argb >> 8 & 255, argb & 255, argb >>> 24);
        }

        void check(int quads, float x, float y, float z, int color) {
            require(vertices == 4 * quads && opaque == 2 * quads && transparent == 2 * quads, "Gradient quads");
            require(lastColor == color, "Inner edge color");
            require(Math.abs(maxX - x) < 0.0001f && Math.abs(maxY - y) < 0.0001f
                    && Math.abs(maxZ - z) < 0.0001f, "Glow bounds");
        }

        @Override public VertexConsumer texture(float u, float v) {
            require((u == 0 || u == 1) && (v == 0 || v == 1), "UV corners");
            uvMask |= 1 << ((int) u + 2 * (int) v);
            return this;
        }
        @Override public VertexConsumer overlay(int u, int v) { return this; }
        @Override public VertexConsumer light(int u, int v) { return this; }
        @Override public VertexConsumer normal(float x, float y, float z) { return this; }
        public VertexConsumer lineWidth(float width) { return this; }
    }
}
