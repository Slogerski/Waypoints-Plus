package pl.slogerski.waypointsplus.core;

public final class WaypointListLayout {
    public static final int TOP = 73;
    public static final int ROW_HEIGHT = 25;
    public static final int SCROLLBAR_WIDTH = 4;
    private int rows;
    private int footerY;
    private int count;
    private double offset;
    private double grabOffset;
    private boolean dragging;

    public void configure(int screenHeight, int count) {
        this.count = Math.max(0, count);
        footerY = Math.max(0, screenHeight - 8 - 20);
        rows = Math.max(0, (footerY - TOP - 6) / ROW_HEIGHT);
        dragging = false;
        scrollTo(offset);
    }

    public int rowCount() { return rows; }
    public int slotCount() { return rows == 0 ? 0 : Math.min(count, rows + 1); }
    public int firstIndex() { return (int) (offset / ROW_HEIGHT); }
    public int bottom() { return TOP + Math.max(0, rows * ROW_HEIGHT - 5); }
    public int footerY() { return footerY; }
    public double offset() { return offset; }
    public double maxScroll() { return rows == 0 ? 0.0 : Math.max(0.0, (count - (double) rows) * ROW_HEIGHT); }
    public boolean scrollable() { return maxScroll() > 0; }
    public int scrollbarX(int left) { return left + 366; }
    public int confirmationX(int left) { return scrollbarX(left) + SCROLLBAR_WIDTH + 4; }
    public boolean containsY(double y) { return y >= TOP && y < bottom(); }

    public int rowY(int index) {
        return TOP + (int) Math.round(index * (double) ROW_HEIGHT - offset);
    }

    public boolean visible(int index) {
        if (index < 0 || index >= count) return false;
        int y = rowY(index);
        return y + 20 > TOP && y < bottom();
    }

    public void scrollTo(double value) {
        offset = Double.isFinite(value) ? Math.max(0.0, Math.min(maxScroll(), value)) : 0;
    }

    public int thumbHeight() {
        int height = bottom() - TOP;
        if (height == 0) return 0;
        double contentHeight = Math.max(height, count * (double) ROW_HEIGHT - 5);
        return Math.min(height, Math.max(24, (int) (height * (double) height / contentHeight)));
    }

    public int thumbTop() {
        int travel = bottom() - TOP - thumbHeight();
        return TOP + (scrollable() ? (int) Math.round(travel * offset / maxScroll()) : 0);
    }

    public boolean pressScrollbar(double x, double y, int left) {
        int barX = scrollbarX(left);
        if (!scrollable() || x < barX || x >= barX + SCROLLBAR_WIDTH || !containsY(y)) return false;
        int top = thumbTop();
        grabOffset = y >= top && y < top + thumbHeight() ? y - top : thumbHeight() / 2.0;
        dragging = true;
        dragScrollbar(y);
        return true;
    }

    public boolean dragScrollbar(double y) {
        if (!dragging) return false;
        int travel = bottom() - TOP - thumbHeight();
        if (travel > 0) scrollTo((y - TOP - grabOffset) * maxScroll() / travel);
        return true;
    }

    public boolean releaseScrollbar() {
        boolean released = dragging;
        dragging = false;
        return released;
    }
}
