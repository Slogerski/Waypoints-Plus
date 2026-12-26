package pl.slogerski.waypointsplus.fabric;

public final class PresetLayoutCheck {
    private PresetLayoutCheck() {
    }

    public static void main(String[] args) {
        WaypointPreset preset = new WaypointPreset();
        preset.padding = 0;
        WaypointPresetLayout layout = new WaypointPresetLayout();
        layout.setText(preset, 0, -20, 10, 40, 9, true);
        layout.resolve(preset);
        equal(-21, layout.left(0), "Text left margin");
        equal(21, layout.right(0), "Text right margin");
        equal(6, layout.top(0), "Text top margin");
        equal(21, layout.bottom(0), "Text bottom margin");
        equal(0, layout.centerX(0), "Text horizontal origin");
        equal(10, layout.textY(preset, 0), "Text vertical origin");
        equal(-21, layout.left(5), "Zero-padding background left");
        equal(21, layout.right(5), "Zero-padding background right");
        equal(6, layout.top(5), "Zero-padding background top");
        equal(21, layout.bottom(5), "Zero-padding background bottom");

        preset.labelLinked = false;
        layout.resolve(preset);
        if (layout.hasPanel()) throw new AssertionError("Unlinked text must not produce a panel");
        preset.labelLinked = true;
        preset.icon = true;
        preset.iconLinked = false;
        layout.set(4, 50, 40, 16, 16, true);
        preset.label.vertical = new WaypointPreset.Anchor(4, 2, 3, -2);
        layout.setText(preset, 0, -20, 10, 40, 9, true);
        layout.resolve(preset);
        equal(38, layout.bottom(0), "Text attachment uses the expanded bounds");
        equal(27, layout.textY(preset, 0), "Attached text vertical origin");
        equal(40, layout.top(4), "Icon bounds unchanged");
        if (!layout.detach(preset, 0, 1)) throw new AssertionError("Text detach failed");
        equal(27, preset.label.y, "Detached text keeps its visible position");
        layout.setText(preset, 0, -20, preset.label.y, 40, 9, true);
        layout.resolve(preset);
        equal(27, layout.textY(preset, 0), "Text position after resolving detached layout");
        equal(38, layout.bottom(0), "Bounds after detaching");

        preset.padding = 2;
        layout.setText(preset, 0, -10, 10, 20, 4.5f, true);
        layout.resolve(preset);
        equal(16.5f, layout.bottom(0), "Scaled text bottom margin");
        equal(4, layout.top(5), "Padding added outside the text bounds");
        equal(19, layout.bottom(5), "Fractional bounds round outward");
        distancePanel();
        designedLayout();
        resizeIcon();
        resizeText();
        resizeAttachedText();
        scaleFields();
        footerLayout();
        classicIcon();
    }

    private static void distancePanel() {
        WaypointPreset preset = new WaypointPreset();
        preset.border = false;
        WaypointPresetLayout layout = new WaypointPresetLayout();
        int panel = WaypointPresetLayout.BORDER;
        layout.setText(preset, 1, 60, 36, 24, 9, true);
        layout.resolve(preset);
        if (!layout.hasPanel()) throw new AssertionError("Distance alone must support a background");
        equal(27, layout.top(panel), "Distance background follows the text");

        preset.distanceLinked = false;
        layout.resolve(preset);
        if (layout.hasPanel()) throw new AssertionError("Removing the final link must hide the panel");
        equal(36, layout.textY(preset, 1), "Removing the link must keep the distance text in place");
        if (layout.targetEdge(preset, 1, 0, layout.left(panel), layout.top(panel), 1) != -1) {
            throw new AssertionError("An absent panel must not be a snap target");
        }

        preset.distanceLinked = true;
        layout.setText(preset, 1, 60, 36, 24, 9, false);
        layout.resolve(preset);
        if (layout.hasPanel()) throw new AssertionError("Hidden distance must not produce a panel");

        layout.setText(preset, 1, 60, 36, 24, 9, true);
        layout.resolve(preset);
        if (!layout.hasPanel()) throw new AssertionError("Showing the linked distance again must restore the panel");

        preset.background = false;
        preset.border = true;
        layout.resolve(preset);
        if (!layout.hasPanel()) throw new AssertionError("A linked border must work without background fill");
        preset.distanceLinked = false;
        layout.resolve(preset);
        if (layout.hasPanel()) throw new AssertionError("An empty border must not be drawn either");
    }

    private static void designedLayout() {
        WaypointPreset preset = WaypointPreset.designed();
        WaypointPresetLayout layout = new WaypointPresetLayout();
        WaypointPresetLayout previous = new WaypointPresetLayout();
        for (int i = 0; i < 4; i++) {
            WaypointPreset.TextPart part = preset.part(i);
            float width = (40 + i * 10) * part.scale;
            layout.setText(preset, i, part.x - width / 2, part.y, width, 9 * part.scale, part.enabled);
            previous.set(i, part.x - width / 2, part.y, width, 9 * part.scale, part.enabled);
        }
        layout.set(4, preset.iconX, preset.iconY, 16 * preset.iconScale, 16 * preset.iconScale, preset.icon);
        previous.set(4, preset.iconX, preset.iconY, 16 * preset.iconScale, 16 * preset.iconScale, preset.icon);
        layout.resolve(preset);
        previous.resolve(preset);
        for (int i = 0; i <= WaypointPresetLayout.BORDER; i++) {
            equal(previous.left(i), layout.left(i), "Designed left " + i);
            equal(previous.right(i), layout.right(i), "Designed right " + i);
            equal(previous.top(i), layout.top(i), "Designed top " + i);
            equal(previous.bottom(i), layout.bottom(i), "Designed bottom " + i);
            if (i < 4) equal(previous.top(i), layout.textY(preset, i), "Designed text origin " + i);
        }
        float distanceY = previous.top(1);
        if (!layout.detach(preset, 1, 1)) throw new AssertionError("Designed text detach failed");
        equal(distanceY, preset.distance.y, "Designed position after detaching");
    }

    private static void resizeIcon() {
        WaypointPreset preset = new WaypointPreset();
        preset.icon = true;
        preset.iconX = 12;
        preset.iconY = 8;
        WaypointPresetLayout layout = new WaypointPresetLayout();
        layout.set(4, preset.iconX, preset.iconY, 16, 16, true);
        layout.resolve(preset);
        var drag = new PresetResize(preset, layout, 4, 100, 100, 2);
        drag.drag(132, 132);
        equal(2, preset.iconScale, "Icon grows proportionally at zoom 2");
        equal(12, preset.iconX, "Icon resize keeps the left edge");
        equal(8, preset.iconY, "Icon resize keeps the top edge");
        drag.drag(0, 0);
        equal(WaypointPreset.MIN_SCALE, preset.iconScale, "Minimum icon scale");
        drag.drag(10000, 10000);
        equal(WaypointPreset.MAX_SCALE, preset.iconScale, "Maximum icon scale");
        drag.drag(100, 100);
        equal(1, preset.iconScale, "Returning to the initial pointer restores the scale");
        if (drag.changed()) throw new AssertionError("Returning to the initial scale should not rebuild the editor");
        var handle = new PresetResize.Handle(25, 30);
        if (!handle.contains(22, 27) || !handle.contains(28, 33) || handle.contains(29, 33)) {
            throw new AssertionError("The entire visible handle should be clickable");
        }
    }

    private static void resizeText() {
        for (int index = 0; index < 4; index++) {
            WaypointPreset preset = new WaypointPreset();
            var part = preset.part(index);
            part.enabled = true;
            part.x = 0;
            part.y = 12;
            WaypointPresetLayout layout = new WaypointPresetLayout();
            setText(layout, preset, index);
            layout.resolve(preset);
            float left = layout.left(index), top = layout.top(index);
            var drag = new PresetResize(preset, layout, index, 100, 100, 2);
            drag.drag(180, 118);
            equal(2, part.scale, "Text scales without scaling its fixed margins");
            setText(layout, preset, index);
            layout.resolve(preset);
            equal(left, layout.left(index), "Text resize keeps the left edge");
            equal(top, layout.top(index), "Text resize keeps the top edge");
        }
    }

    private static void resizeAttachedText() {
        WaypointPreset preset = new WaypointPreset();
        preset.icon = true;
        var part = preset.coordinates;
        part.enabled = true;
        part.horizontal = new WaypointPreset.Anchor(4, 1, 1, -2);
        part.vertical = new WaypointPreset.Anchor(4, 3, 3, 1);
        WaypointPresetLayout layout = new WaypointPresetLayout();
        layout.set(4, 50, 40, 16, 16, true);
        setText(layout, preset, 2);
        layout.resolve(preset);
        float left = layout.left(2), top = layout.top(2);
        new PresetResize(preset, layout, 2, 100, 100, 1).drag(140, 109);
        setText(layout, preset, 2);
        layout.resolve(preset);
        equal(left, layout.left(2), "Attached text resize keeps the left edge");
        equal(top, layout.top(2), "Attached text resize keeps the top edge");
        if (part.horizontal.target != 4 || part.vertical.target != 4 || !WaypointPresetLayout.valid(preset)) {
            throw new AssertionError("Resizing should preserve attached elements");
        }

        preset.icon = false;
        layout.set(4, 50, 40, 16, 16, false);
        setText(layout, preset, 2);
        layout.resolve(preset);
        left = layout.left(2);
        float horizontalGap = part.horizontal.offset;
        new PresetResize(preset, layout, 2, 100, 100, 1).drag(140, 109);
        setText(layout, preset, 2);
        layout.resolve(preset);
        equal(horizontalGap, part.horizontal.offset, "Resize does not edit an inactive attachment");
        equal(left, layout.left(2), "Inactive attachment follows unanchored positioning");
    }

    private static void setText(WaypointPresetLayout layout, WaypointPreset preset, int index) {
        var part = preset.part(index);
        float width = 40 * part.scale;
        layout.setText(preset, index, part.x - width / 2, part.y, width, 9 * part.scale, true);
    }

    private static void scaleFields() {
        var footer = new StringBuilder("0,40");
        var sidebar = new StringBuilder("1.00");
        var other = new StringBuilder("1.88");
        var fields = new PresetScaleFields<StringBuilder>(StringBuilder::toString,
                (box, text) -> box.replace(0, box.length(), text));
        fields.add(2, footer);
        fields.add(2, sidebar);
        fields.add(4, other);
        float scale = PresetScaleFields.parse(footer.toString());
        equal(0.40f, scale, "Decimal comma is accepted");
        equal(1.88f, PresetScaleFields.parse(other.toString()), "Decimal point is accepted");
        fields.sync(2, scale, footer);
        if (!"0,40".contentEquals(footer) || !"0.40".contentEquals(sidebar) || !"1.88".contentEquals(other)) {
            throw new AssertionError("Only other fields for the edited part should synchronize");
        }
        fields.sync(2, 1, null);
        if (!"1.00".contentEquals(footer) || !"1.00".contentEquals(sidebar) || !"1.88".contentEquals(other)) {
            throw new AssertionError("Reset should return only the selected object to a scale of 1.00");
        }
        for (String invalid : new String[]{"", "0.", "0.24", "8.01", "NaN", "Infinity"}) {
            if (!Float.isNaN(PresetScaleFields.parse(invalid))) throw new AssertionError("Invalid scale accepted: " + invalid);
        }
        equal(0.8007152f, PresetScaleFields.parse(PresetScaleFields.format(0.8007152f)), "Imported scale keeps its precision");
    }

    private static void footerLayout() {
        for (int width = 394; width <= 620; width++) {
            for (int left : new int[]{0, 7, 100}) {
                for (int restoreLabelWidth : new int[]{-1, 80, 110}) {
                    int right = left + width;
                    var footer = PresetEditorFooter.layout(left, right, 85, restoreLabelWidth);
                    if (footer.resetX() != left + 8 || footer.resetX() + footer.resetWidth() + 4 != footer.scaleX()
                            || footer.scaleX() + PresetEditorFooter.SCALE_WIDTH + 8 != footer.restoreX()
                            || footer.actionWidth() < 46 || footer.actionWidth() > 80
                            || footer.saveX() + footer.actionWidth() + 8 != footer.exitX()
                            || footer.exitX() + footer.actionWidth() != right - 8) {
                        throw new AssertionError("Footer actions must align to the right with an eight-pixel margin");
                    }
                    int controlsRight = footer.scaleX() + PresetEditorFooter.SCALE_WIDTH;
                    if (restoreLabelWidth < 0) {
                        if (footer.restoreWidth() != 0) throw new AssertionError("Custom presets must not have a factory reset");
                    } else {
                        if (footer.restoreWidth() <= 0) throw new AssertionError("Built-in presets must have a factory reset");
                        controlsRight = footer.restoreX() + footer.restoreWidth();
                    }
                    if (controlsRight + 8 > footer.saveX()) {
                        throw new AssertionError("Left-hand footer controls must not overlap Save");
                    }
                }
            }
        }
    }

    private static void classicIcon() {
        WaypointPreset preset = new WaypointPreset();
        preset.id = WaypointPreset.DEFAULT_ICON_ID;
        if (WaypointPreset.editable(preset.id) || WaypointPreset.editable("default")) {
            throw new AssertionError("Classic presets must not be editable");
        }
        if (!preset.classicIcon()) throw new AssertionError("Original Default + Icon should keep the classic renderer");
        preset.customized = true;
        if (preset.classicIcon()) throw new AssertionError("Existing Default + Icon overrides must keep their layout");
        WaypointPreset single = WaypointPreset.singleIcon();
        if (!WaypointPreset.editable(single.id) || !"waypointsplus:exclamation".equals(single.item)
                || !single.icon || single.iconLinked || !single.distanceLinked || single.padding != 0) {
            throw new AssertionError("Single Icon must keep the new factory layout");
        }
        equal(-7.128482f, single.iconX, "Single Icon icon X");
        equal(-6.3678603f, single.iconY, "Single Icon icon Y");
        equal(0.6671876f, single.distance.x, "Single Icon distance X");
        equal(16.005842f, single.distance.y, "Single Icon distance Y");
        if (!"waypointsplus:heart".equals(WaypointPreset.designed().item)) {
            throw new AssertionError("Designed must use the built-in heart");
        }
    }

    private static void equal(float expected, float actual, String scenario) {
        if (Math.abs(expected - actual) > 0.0001f) {
            throw new AssertionError(scenario + ": expected " + expected + ", got " + actual);
        }
    }
}
