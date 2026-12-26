package pl.slogerski.waypointsplus.core;

public record AdvancedSettingsLayout(int left, int right, int footerY) {
    public static final int SEPARATOR_COLOR = 0xB3000000;
    public static AdvancedSettingsLayout of(int width, int height) {
        int contentWidth = Math.min(Math.max(0, width - 16), Math.max(280, Math.round(width * 0.6f)));
        int left = (width - contentWidth) / 2;
        return new AdvancedSettingsLayout(left, left + contentWidth, Math.max(0, height - 28));
    }

    public int resetWidth() { return Math.min(132, Math.max(0, (right - left - 32) / 2)); }
    public int sideButtonWidth() { return Math.min(78, Math.max(0, (right - left - resetWidth() - 32) / 2)); }
    public static int toggleColor(boolean enabled) { return enabled ? 0xFF55FF55 : 0xFFFF5555; }
}
