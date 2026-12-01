package pl.slogerski.waypointsplus.fabric;

final class PresetResize {
    private final WaypointPreset preset;
    private final int part;
    private final double mouseX, mouseY;
    private final float scale, zoom;
    private final float width, height;
    private final Axis horizontal, vertical;

    PresetResize(WaypointPreset preset, WaypointPresetLayout layout, int part, double x, double y, float zoom) {
        this.preset = preset;
        this.part = part;
        this.mouseX = x;
        this.mouseY = y;
        this.zoom = zoom;
        scale = preset.partScale(part);
        width = layout.contentSize(preset, part, 0) / scale;
        height = layout.contentSize(preset, part, 1) / scale;
        horizontal = axis(layout, 0, width);
        vertical = axis(layout, 1, height);
    }

    void drag(double x, double y) {
        double delta = ((x - mouseX) * width + (y - mouseY) * height) / (zoom * (width * width + height * height));
        if (!Double.isFinite(delta)) return;
        float resized = delta == 0 ? scale : (float) (Math.round((scale + delta) * 100) / 100.0);
        resized = Math.max(WaypointPreset.MIN_SCALE, Math.min(WaypointPreset.MAX_SCALE, resized));
        preset.setPartScale(part, resized);
        move(horizontal, resized - scale);
        move(vertical, resized - scale);
    }

    boolean changed() { return scale != preset.partScale(part); }

    private Axis axis(WaypointPresetLayout layout, int axis, float size) {
        WaypointPreset.Anchor anchor = preset.anchor(part, axis);
        if (anchor != null && layout.active(anchor.target)) {
            return new Axis(anchor, anchor.offset, (anchor.ownEdge & 1) == 0 ? 0 : size);
        }
        float position = part == 4 ? (axis == 0 ? preset.iconX : preset.iconY)
                : (axis == 0 ? preset.part(part).x : preset.part(part).y);
        return new Axis(null, position, part < 4 && axis == 0 ? size / 2 : 0);
    }

    private void move(Axis axis, float delta) {
        if (axis.step == 0) return;
        float value = Math.max(-512, Math.min(512, axis.position + delta * axis.step));
        if (axis.anchor != null) axis.anchor.offset = value;
        else preset.part(part).x = value;
    }

    private record Axis(WaypointPreset.Anchor anchor, float position, float step) { }

    record Handle(int x, int y) {
        static final int HALF = 3;

        boolean contains(double mouseX, double mouseY) {
            return mouseX >= x - HALF && mouseX < x + HALF + 1
                    && mouseY >= y - HALF && mouseY < y + HALF + 1;
        }
    }
}
