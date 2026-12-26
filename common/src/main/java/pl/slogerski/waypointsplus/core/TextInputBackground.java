package pl.slogerski.waypointsplus.core;

public final class TextInputBackground {
    private static final int COLOR = 0x99000000;

    private TextInputBackground() { }

    @FunctionalInterface public interface Fill<T> {
        void draw(T target, int left, int top, int right, int bottom, int color);
    }

    public static <T> void draw(T target, int x, int y, int width, int height, Fill<T> fill) {
        if (width <= 0 || height <= 0) return;
        int corner = Math.min(2, Math.min(width, height) / 2);
        fill.draw(target, x + corner, y, x + width - corner, y + corner, COLOR);
        fill.draw(target, x, y + corner, x + width, y + height - corner, COLOR);
        fill.draw(target, x + corner, y + height - corner, x + width - corner, y + height, COLOR);
    }
}
