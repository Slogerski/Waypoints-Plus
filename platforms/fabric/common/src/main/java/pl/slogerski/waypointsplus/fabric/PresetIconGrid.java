package pl.slogerski.waypointsplus.fabric;

import java.util.ArrayList;
import java.util.List;

abstract class PresetIconGrid<C> {
    private static final int COLUMNS = 12;
    private static final int STEP = 24;
    private static final int TILE = 22;
    private static final int TILE_BORDER = 0xB3000000;
    private static final int GRID_WIDTH = COLUMNS * STEP - STEP + TILE;
    private static final int RECENT_TOP = 12;
    private static final int RECENT_BAR = 61;
    private static final int CATALOG_TOP = 70;
    private static final int VIEWPORT_HEIGHT = 149;
    private static final int SCROLL_TRACK = 0x805A5A5A;
    private static final int SCROLL_THUMB = 0xFF969696;
    private static final int SCROLL_THUMB_HOVERED = 0xFFB8B8B8;
    private static final int HEADER = 13;
    private final List<PresetIcons.Entry> catalog;
    private List<PresetIcons.Entry> recent = List.of();
    private List<Section> sections = List.of();
    private List<Tile> visibleTiles = List.of();
    private int x, y, recentColumn, catalogScroll, catalogHeight;
    private boolean draggingScrollbar, draggingRecent;
    private double scrollbarGrabOffset;

    PresetIconGrid(List<PresetIcons.Entry> catalog) {
        this.catalog = catalog;
    }

    void position(int x, int y, List<PresetIcons.Entry> recent) {
        this.x = x;
        this.y = y;
        this.recent = recent;
        draggingScrollbar = draggingRecent = false;
        recentColumn = Math.min(recentColumn, maxRecentColumn());
        updateTiles();
    }

    void filter(String query) {
        String[] terms = PresetIcons.searchKey(query).split("\\s+");
        List<Section> filtered = new ArrayList<>();
        int top = 0;
        for (PresetIcons.Category category : PresetIcons.Category.values()) {
            List<PresetIcons.Entry> icons = new ArrayList<>();
            for (PresetIcons.Entry entry : catalog) {
                if (entry.category() == category && matches(entry, terms)) icons.add(entry);
            }
            if (icons.isEmpty()) continue;
            String resolution = icons.get(0).resolution();
            if (icons.stream().map(PresetIcons.Entry::size).distinct().count() > 1) resolution = "";
            String label = category.label() + (resolution.isEmpty() ? "" : "  " + resolution);
            filtered.add(new Section(label, icons, top));
            top += HEADER + ((icons.size() + COLUMNS - 1) / COLUMNS) * STEP + 5;
        }
        sections = filtered;
        catalogHeight = CATALOG_TOP + top;
        catalogScroll = 0;
        draggingScrollbar = draggingRecent = false;
        updateTiles();
    }

    private static boolean matches(PresetIcons.Entry entry, String[] terms) {
        String search = entry.searchText();
        for (String term : terms) if (!search.contains(term)) return false;
        return true;
    }

    void draw(C context, int mouseX, int mouseY) {
        PresetIcons.Entry hovered = null;
        for (Tile tile : visibleTiles) {
            if (tile.contains(mouseX, mouseY)) hovered = tile.entry;
        }
        clip(context, x, y, x + GRID_WIDTH, y + VIEWPORT_HEIGHT);
        try {
            text(context, UiText.get("Recently Used", "Ostatnio używane"), x, y - catalogScroll, 0xFFE0E0E0);
            if (recent.isEmpty()) {
                text(context, UiText.get("No recent icons", "Brak ostatnio używanych ikon"),
                        x + 5, y + RECENT_TOP + 6 - catalogScroll, 0xFFC0C0C0);
            }
            int maxRecent = maxRecentColumn();
            if (maxRecent > 0) recentBar(context, mouseX, mouseY);
            if (sections.isEmpty()) {
                text(context, UiText.get("No matching icons", "Nie znaleziono ikon"),
                        x, y + CATALOG_TOP - catalogScroll, 0xFFC0C0C0);
            }
            for (Section section : sections) {
                int top = y + CATALOG_TOP + section.top - catalogScroll;
                if (top >= y + VIEWPORT_HEIGHT) break;
                if (top + 9 > y) text(context, section.label, x, top, 0xFFE0E0E0);
            }
            for (Tile tile : visibleTiles) tile(context, tile.entry, tile.x, tile.y);
        } finally {
            unclip(context);
        }
        int maxCatalog = maxCatalogScroll();
        if (maxCatalog > 0) scrollbar(context, mouseX, mouseY);
        if (hovered != null) text(context, hovered.label() + "  " + hovered.resolution(), x, y + 152, 0xFFC0C0C0);
    }

    private void tile(C context, PresetIcons.Entry entry, int x, int y) {
        int right = x + TILE, bottom = y + TILE;
        fill(context, x + 2, y, right - 2, y + 1, TILE_BORDER);
        fill(context, x + 1, y + 1, x + 2, y + 2, TILE_BORDER);
        fill(context, right - 2, y + 1, right - 1, y + 2, TILE_BORDER);
        fill(context, x, y + 2, x + 1, bottom - 1, TILE_BORDER);
        fill(context, right - 1, y + 2, right, bottom - 1, TILE_BORDER);
        fill(context, x + 1, bottom - 1, right - 1, bottom, TILE_BORDER);
        icon(context, entry, x + 3, y + 3);
    }

    private int recentThumbWidth() {
        return Math.max(24, GRID_WIDTH * COLUMNS / (COLUMNS + maxRecentColumn()));
    }

    private int recentThumbLeft() {
        return x + (int) Math.round((double) (GRID_WIDTH - recentThumbWidth()) * recentColumn / maxRecentColumn());
    }

    private void recentBar(C context, int mouseX, int mouseY) {
        int top = y + RECENT_BAR - catalogScroll;
        int left = recentThumbLeft(), right = left + recentThumbWidth();
        int color = contains(mouseX, mouseY, left, top, right - left, 4) ? SCROLL_THUMB_HOVERED : SCROLL_THUMB;
        fill(context, x, top + 1, x + GRID_WIDTH, top + 3, SCROLL_TRACK);
        fill(context, left, top + 1, right, top + 3, color);
        if (right - left > 2) fill(context, left + 1, top, right - 1, top + 4, color);
    }

    private int thumbHeight() {
        return Math.min(VIEWPORT_HEIGHT, Math.max(24, VIEWPORT_HEIGHT * VIEWPORT_HEIGHT / catalogHeight));
    }

    private int thumbTop() {
        int travel = VIEWPORT_HEIGHT - thumbHeight();
        return y + (int) Math.round((double) travel * catalogScroll / maxCatalogScroll());
    }

    private void scrollbar(C context, int mouseX, int mouseY) {
        int left = x + GRID_WIDTH + 4;
        int top = thumbTop(), bottom = top + thumbHeight();
        int color = contains(mouseX, mouseY, left, top, 4, bottom - top) ? SCROLL_THUMB_HOVERED : SCROLL_THUMB;
        fill(context, left + 1, y, left + 3, y + VIEWPORT_HEIGHT, SCROLL_TRACK);
        fill(context, left + 1, top, left + 3, bottom, color);
        if (bottom - top > 2) fill(context, left, top + 1, left + 4, bottom - 1, color);
    }

    boolean click(double mouseX, double mouseY, int button) {
        if (button != 0) return false;
        if (maxRecentColumn() > 0 && contains(mouseX, mouseY, x, y, GRID_WIDTH, VIEWPORT_HEIGHT)
                && contains(mouseX, mouseY, x, y + RECENT_BAR - catalogScroll - 1, GRID_WIDTH, 6)) {
            int left = recentThumbLeft();
            scrollbarGrabOffset = mouseX >= left && mouseX < left + recentThumbWidth()
                    ? mouseX - left : recentThumbWidth() / 2.0;
            draggingRecent = true;
            draggingScrollbar = false;
            scrollFromMouse(mouseX, mouseY);
            return true;
        }
        if (maxCatalogScroll() > 0 && contains(mouseX, mouseY, x + GRID_WIDTH + 2, y, 8, VIEWPORT_HEIGHT)) {
            int top = thumbTop();
            scrollbarGrabOffset = mouseY >= top && mouseY < top + thumbHeight() ? mouseY - top : thumbHeight() / 2.0;
            draggingScrollbar = true;
            draggingRecent = false;
            scrollFromMouse(mouseX, mouseY);
            return true;
        }
        return false;
    }

    boolean scroll(double mouseX, double mouseY, double horizontal, double vertical) {
        if (contains(mouseX, mouseY, x, y, GRID_WIDTH + 10, VIEWPORT_HEIGHT)) {
            if (horizontal != 0 && mouseY >= y - catalogScroll && mouseY < y + CATALOG_TOP - catalogScroll) {
                setScroll(recentColumn - (int) Math.signum(horizontal) * 2, catalogScroll);
                return true;
            }
            setScroll(recentColumn, catalogScroll - (int) Math.round(vertical * STEP));
            return true;
        }
        return false;
    }

    List<Tile> visibleTiles() { return visibleTiles; }

    boolean drag(double mouseX, double mouseY, int button) {
        if ((!draggingScrollbar && !draggingRecent) || button != 0) return false;
        scrollFromMouse(mouseX, mouseY);
        return true;
    }

    boolean release(int button) {
        if ((!draggingScrollbar && !draggingRecent) || button != 0) return false;
        draggingScrollbar = draggingRecent = false;
        return true;
    }

    private void scrollFromMouse(double mouseX, double mouseY) {
        if (draggingRecent) {
            int travel = GRID_WIDTH - recentThumbWidth();
            if (travel > 0) setScroll((int) Math.round((mouseX - x - scrollbarGrabOffset)
                    * maxRecentColumn() / travel), catalogScroll);
            return;
        }
        int travel = VIEWPORT_HEIGHT - thumbHeight();
        if (travel > 0) setScroll(recentColumn,
                (int) Math.round((mouseY - y - scrollbarGrabOffset) * maxCatalogScroll() / travel));
    }

    private void setScroll(int column, int vertical) {
        column = clamp(column, maxRecentColumn());
        vertical = clamp(vertical, maxCatalogScroll());
        if (column == recentColumn && vertical == catalogScroll) return;
        recentColumn = column;
        catalogScroll = vertical;
        updateTiles();
    }

    private void updateTiles() {
        List<Tile> tiles = new ArrayList<>();
        int start = recentColumn * 2;
        int end = Math.min(start + COLUMNS * 2, recent.size());
        int viewportTop = y, viewportBottom = y + VIEWPORT_HEIGHT;
        for (int i = start; i < end; i++) {
            int tx = x + (i - start) / 2 * STEP, ty = y + RECENT_TOP + i % 2 * STEP - catalogScroll;
            if (ty + TILE <= viewportTop || ty >= viewportBottom) continue;
            tiles.add(new Tile(recent.get(i), tx, ty, Math.max(ty, viewportTop), Math.min(ty + TILE, viewportBottom)));
        }
        for (Section section : sections) {
            int top = y + CATALOG_TOP + section.top - catalogScroll + HEADER;
            if (top >= viewportBottom) break;
            int firstRow = Math.max(0, (viewportTop - top) / STEP);
            for (int i = firstRow * COLUMNS; i < section.icons.size(); i++) {
                int ty = top + i / COLUMNS * STEP;
                if (ty + TILE <= viewportTop) continue;
                if (ty >= viewportBottom) break;
                int tx = x + i % COLUMNS * STEP;
                tiles.add(new Tile(section.icons.get(i), tx, ty, Math.max(ty, viewportTop),
                        Math.min(ty + TILE, viewportBottom)));
            }
        }
        visibleTiles = List.copyOf(tiles);
    }

    private int maxRecentColumn() { return Math.max(0, (recent.size() + 1) / 2 - COLUMNS); }
    private int maxCatalogScroll() { return Math.max(0, catalogHeight - VIEWPORT_HEIGHT); }
    private static int clamp(int value, int max) { return Math.max(0, Math.min(value, max)); }
    private static boolean contains(double x, double y, int left, int top, int width, int height) {
        return x >= left && x < left + width && y >= top && y < top + height;
    }

    protected abstract void fill(C context, int left, int top, int right, int bottom, int color);
    protected abstract void text(C context, String label, int x, int y, int color);
    protected abstract void icon(C context, PresetIcons.Entry entry, int x, int y);
    protected abstract void clip(C context, int left, int top, int right, int bottom);
    protected abstract void unclip(C context);

    private record Section(String label, List<PresetIcons.Entry> icons, int top) { }

    record Tile(PresetIcons.Entry entry, int x, int y, int top, int bottom) {
        int width() { return TILE; }
        int height() { return bottom - top; }
        boolean contains(double mouseX, double mouseY) {
            return PresetIconGrid.contains(mouseX, mouseY, x, top, width(), height());
        }
    }
}
