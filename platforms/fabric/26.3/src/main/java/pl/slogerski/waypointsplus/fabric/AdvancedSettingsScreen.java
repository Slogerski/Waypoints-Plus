package pl.slogerski.waypointsplus.fabric;

import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.network.chat.Component;

import pl.slogerski.waypointsplus.core.AdvancedSettingsLayout;

import java.util.ArrayList;
import java.util.List;

final class AdvancedSettingsScreen extends WaypointScreen {
    private static final int CONTENT_HEIGHT = 330;
    private static final int SCROLL_STEP = 18;
    private static final int SCROLL_TRACK = 0x805A5A5A;
    private static final int SCROLL_THUMB = 0xFF969696;
    private static final int SCROLL_THUMB_HOVERED = 0xFFB8B8B8;
    private static final int SEPARATOR_COLOR = AdvancedSettingsLayout.SEPARATOR_COLOR;

    private final WaypointSettingsScreen settingsScreen;
    private final List<ScrollEntry> scrollWidgets = new ArrayList<>();
    private final List<AbstractWidget> fixedWidgets = new ArrayList<>();
    private Button saveButton;
    private EditBox scale;
    private EditBox textColor;
    private EditBox backgroundColor;
    private EditBox markerTint;
    private EditBox smartDistance;
    private int left, right, footerY;
    private static final int TOP = 4;
    private double scrollOffset;
    private boolean draggingScrollbar;
    private double scrollbarGrabOffset;

    AdvancedSettingsScreen(WaypointSettingsScreen settingsScreen) {
        super(Component.literal(UiText.get("Advanced Settings", "Ustawienia zaawansowane")));
        this.settingsScreen = settingsScreen;
    }

    @Override protected void init() {
        scrollWidgets.clear();
        fixedWidgets.clear();
        AdvancedSettingsLayout layout = AdvancedSettingsLayout.of(width, height);
        left = layout.left();
        right = layout.right();
        footerY = layout.footerY();
        int sideWidth = layout.sideButtonWidth();
        int resetWidth = layout.resetWidth();
        draggingScrollbar = false;
        WaypointSettings settings = WaypointsPlusClient.config().settings();
        scrollChild(Button.builder(Component.literal(UiText.get("Open", "Otwórz")),
                button -> minecraft.gui.setScreen(new WaypointPresetsScreen(this)))
                .pos(right - 92, 0).size(82, 18).build(), 6);
        scrollChild(Button.builder(Component.literal(settings.deathWaypoints ? "ON" : "OFF"),
                button -> {
                    settings.deathWaypoints = !settings.deathWaypoints;
                    button.setMessage(Component.literal(settings.deathWaypoints ? "ON" : "OFF"));
                    markDirty();
                })
                .pos(right - 92, 0).size(82, 18).build(), 31);
        scrollChild(Button.builder(Component.literal(settings.menuBackground ? "ON" : "OFF"),
                button -> toggleMenuBackground(button))
                .pos(right - 92, 0).size(82, 18).build(), 56);
        scrollChild(Button.builder(Component.literal(settings.crossDimensionWaypoints ? "ON" : "OFF"),
                button -> toggleCrossDimensionWaypoints(button))
                .pos(right - 92, 0).size(82, 18).build(), 81);
        scale = field(right - 92, 106, 82, String.valueOf(settings.scale), "Scale");
        scale.setMaxLength(5);
        scale.setResponder(value -> applyScale());
        textColor = field(right - 92, 131, 82, String.format("%08X", settings.textArgb), "Text");
        textColor.setMaxLength(9);
        textColor.setResponder(value -> applyArgb(value, true));
        backgroundColor = field(right - 92, 156, 82, String.format("%08X", settings.backgroundArgb), "Background");
        backgroundColor.setMaxLength(9);
        backgroundColor.setResponder(value -> applyArgb(value, false));
        markerTint = new EditBox(font, right - 87, 0, 72, 10,
                Component.literal(UiText.get("Marker Tint", "Zabarwienie znacznika")));
        markerTint.setBordered(false);
        markerTint.setMaxLength(3);
        markerTint.setValue(Integer.toString(settings.markerTintPercent));
        markerTint.setResponder(value -> applyMarkerTint());
        scrollChild(markerTint, 186);
        scrollChild(Button.builder(Component.literal(UiText.get("Palette", "Paleta")),
                button -> openColorPicker(true))
                .pos(right - 162, 0).size(64, 18).build(), 131);
        scrollChild(Button.builder(Component.literal(UiText.get("Palette", "Paleta")),
                button -> openColorPicker(false))
                .pos(right - 162, 0).size(64, 18).build(), 156);
        scrollChild(Button.builder(Component.literal(settings.matchTextToBorder ? "ON" : "OFF"),
                button -> toggleTextBorderMatch(button))
                .pos(right - 92, 0).size(82, 18).build(), 206);
        scrollChild(Button.builder(Component.literal(settings.smartWaypoints ? "ON" : "OFF"), button -> {
            settings.smartWaypoints = !settings.smartWaypoints;
            button.setMessage(Component.literal(settings.smartWaypoints ? "ON" : "OFF"));
            markDirty();
        }).pos(right - 92, 0).size(82, 18).tooltip(Tooltip.create(Component.literal(UiText.get(
                "Group 3 or more overlapping waypoints beyond Grouping Distance.",
                "Grupuj co najmniej 3 nakładające się waypointy powyżej odległości grupowania.")))).build(), 231);
        smartDistance = field(right - 92, 256, 82, Integer.toString(settings.smartDistance),
                UiText.get("Grouping Distance", "Odległość grupowania"));
        smartDistance.setMaxLength(6);
        smartDistance.setResponder(this::applySmartDistance);
        scrollChild(Button.builder(Component.literal(settings.metersOnly ? "ON" : "OFF"), button -> {
            settings.metersOnly = !settings.metersOnly;
            button.setMessage(Component.literal(settings.metersOnly ? "ON" : "OFF"));
            markDirty();
        }).pos(right - 92, 0).size(82, 18).build(), 281);
        scrollChild(Button.builder(Component.literal(UiText.get("Shader Settings", "Ustawienia shaderów")),
                button -> minecraft.gui.setScreen(new ShaderSettingsScreen(() -> minecraft.gui.setScreen(this), settingsScreen)))
                .pos(right - 130, 0).size(120, 18).build(), 306);
        fixedChild(Button.builder(Component.literal(UiText.get("Reset Settings", "Resetuj ustawienia")),
                button -> resetSettings())
                .pos(width / 2 - resetWidth / 2, footerY).size(resetWidth, 20).build());
        saveButton = fixedChild(Button.builder(saveLabel(), button -> save())
                .pos(left + 10, footerY).size(sideWidth, 20).build());
        saveButton.active = settingsScreen.hasUnsavedChanges();
        fixedChild(Button.builder(Component.literal(UiText.get("Back", "Wróć")), button -> onClose())
                .pos(right - 10 - sideWidth, footerY).size(sideWidth, 20).build());
        fixedChild(Button.builder(Component.literal("?"), button -> {
            String language = "pl".equals(settings.language) ? "pl" : "en";
            com.mojang.blaze3d.Blaze3D.openUri(java.net.URI.create("https://slogerski.github.io/Waypoints-Plus/?lang="
                    + language + "#settings"));
        }).pos(right - 19, TOP + 5).size(14, 14).build());
        setScroll(scrollOffset);
    }

    private void save() {
        settingsScreen.saveAdvanced();
        updateSaveButton();
    }

    void savePresetPreference() {
        settingsScreen.savePresetPreference();
    }

    private void updateSaveButton() {
        if (saveButton == null) return;
        saveButton.setMessage(saveLabel());
        saveButton.active = settingsScreen.hasUnsavedChanges();
    }

    private EditBox field(int x, int contentY, int width, String value, String hint) {
        EditBox field = new EditBox(font, x + 5, 0, width - 10, 10, Component.literal(hint));
        field.setBordered(false);
        field.setValue(value);
        scrollChild(field, contentY + 5);
        return field;
    }

    private <T extends AbstractWidget> T scrollChild(T widget, int contentY) {
        addRenderableWidget(widget);
        scrollWidgets.add(new ScrollEntry(widget, contentY));
        return widget;
    }

    private <T extends AbstractWidget> T fixedChild(T widget) {
        addRenderableWidget(widget);
        fixedWidgets.add(widget);
        return widget;
    }

    private int viewportTop() {
        return TOP + 34;
    }

    private int viewportBottom() {
        return Math.max(viewportTop(), footerY - 6);
    }

    private int maxScroll() {
        return Math.max(0, CONTENT_HEIGHT - (viewportBottom() - viewportTop()));
    }

    private void setScroll(double value) {
        scrollOffset = Math.max(0.0, Math.min(maxScroll(), value));
        int viewportTop = viewportTop();
        for (ScrollEntry entry : scrollWidgets) {
            entry.widget.setY(viewportTop + entry.contentY - (int)Math.round(scrollOffset));
            GuiAccess.setVisible(entry.widget, entry.widget.getY() + entry.widget.getHeight() > viewportTop
                    && entry.widget.getY() < viewportBottom());
        }
    }

    private void applyScale() {
        if (scale == null || scale.getValue().isEmpty()) return;
        try {
            float value = Math.max(0.25f, Math.min(4.0f, Float.parseFloat(scale.getValue().replace(',', '.'))));
            WaypointSettings settings = WaypointsPlusClient.config().settings();
            if (Float.compare(settings.scale, value) != 0) {
                settings.scale = value;
                markDirty();
            }
        } catch (NumberFormatException ignored) { }
    }

    private void applySmartDistance(String text) {
        try {
            int distance = Integer.parseInt(text);
            if (distance < 1 || distance > 100000) return;
            WaypointSettings settings = WaypointsPlusClient.config().settings();
            if (settings.smartDistance != distance) {
                settings.smartDistance = distance;
                markDirty();
            }
        } catch (NumberFormatException ignored) { }
    }

    private void applyArgb(String value, boolean text) {
        String hex = value.replace("#", "");
        if (hex.length() != 8) return;
        try {
            int color = (int)Long.parseLong(hex, 16);
            WaypointSettings settings = WaypointsPlusClient.config().settings();
            if ((text ? settings.textArgb : settings.backgroundArgb) != color) {
                if (text) settings.textArgb = color;
                else settings.backgroundArgb = color;
                markDirty();
            }
        } catch (NumberFormatException ignored) { }
    }

    private void markDirty() {
        settingsScreen.markDirty();
        updateSaveButton();
    }

    private void applyMarkerTint() {
        if (markerTint == null || markerTint.getValue().isEmpty()) return;
        try {
            int value = Math.max(0, Math.min(100, Integer.parseInt(markerTint.getValue())));
            WaypointSettings settings = WaypointsPlusClient.config().settings();
            if (settings.markerTintPercent != value) {
                settings.markerTintPercent = value;
                markDirty();
            }
        } catch (NumberFormatException ignored) { }
    }

    private void resetSettings() {
        WaypointsPlusClient.config().settings().resetDefaults();
        WaypointsPlusClient.config().resetLanguage();
        settingsScreen.markDirty();
        minecraft.gui.setScreen(new AdvancedSettingsScreen(settingsScreen));
    }

    private void toggleMenuBackground(Button button) {
        WaypointSettings settings = WaypointsPlusClient.config().settings();
        settings.menuBackground = !settings.menuBackground;
        button.setMessage(Component.literal(settings.menuBackground ? "ON" : "OFF"));
        markDirty();
    }

    private void toggleCrossDimensionWaypoints(Button button) {
        WaypointSettings settings = WaypointsPlusClient.config().settings();
        settings.crossDimensionWaypoints = !settings.crossDimensionWaypoints;
        button.setMessage(Component.literal(settings.crossDimensionWaypoints ? "ON" : "OFF"));
        markDirty();
    }

    private void toggleTextBorderMatch(Button button) {
        WaypointSettings settings = WaypointsPlusClient.config().settings();
        settings.matchTextToBorder = !settings.matchTextToBorder;
        button.setMessage(Component.literal(settings.matchTextToBorder ? "ON" : "OFF"));
        markDirty();
    }

    private void openColorPicker(boolean text) {
        WaypointSettings settings = WaypointsPlusClient.config().settings();
        int color = text ? settings.textArgb : settings.backgroundArgb;
        minecraft.gui.setScreen(new ColorPickerScreen(this, String.format("%08X", color),
                value -> applyColor(value, text), () -> resetColor(text)));
    }

    private void resetColor(boolean text) {
        applyColor(text ? "FFE0E0E0" : "E01C1C1C", text);
    }

    private void applyColor(String value, boolean text) {
        try {
            int color = (int)Long.parseLong(value.replace("#", ""), 16);
            WaypointSettings settings = WaypointsPlusClient.config().settings();
            if (text) {
                settings.textArgb = color;
                textColor.setValue(String.format("%08X", color));
            } else {
                settings.backgroundArgb = color;
                backgroundColor.setValue(String.format("%08X", color));
            }
            markDirty();
        } catch (NumberFormatException ignored) { }
    }

    private Component saveLabel() {
        return Component.literal(settingsScreen.hasUnsavedChanges()
                ? UiText.get("Not Saved", "Niezapisane")
                : UiText.get("Saved", "Zapisano"));
    }

    @Override public void drawScreen(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta) {
        if (pl.slogerski.waypointsplus.core.UiRenderBudget.shouldRenderBlur(this, width, height,
                WaypointsPlusClient.config().settings().menuBackground)) {
            super.drawBackground(context, mouseX, mouseY, delta);
        }
        int contentTop = viewportTop() - (int)Math.round(scrollOffset);
        context.enableScissor(left + 4, viewportTop(), right - 9, viewportBottom());
        for (int y = 26; y < CONTENT_HEIGHT - 4; y += 25) {
            context.fill(left + 10, contentTop + y, right - 10, contentTop + y + 1, SEPARATOR_COLOR);
        }
        GuiPalette.textInput(context, right - 92, contentTop + 106, 82, 18);
        GuiPalette.textInput(context, right - 92, contentTop + 131, 82, 18);
        GuiPalette.textInput(context, right - 92, contentTop + 156, 82, 18);
        GuiPalette.textInput(context, right - 92, contentTop + 181, 82, 18);
        GuiPalette.textInput(context, right - 92, contentTop + 256, 82, 18);
        WaypointSettings settings = WaypointsPlusClient.config().settings();
        context.text(font, UiText.get("Presets", "Szablony"),
                left + 12, contentTop + 11, 0xFFFFFFFF);
        context.text(font, UiText.get("Death Waypoints", "Waypointy śmierci"),
                left + 12, contentTop + 36, AdvancedSettingsLayout.toggleColor(settings.deathWaypoints));
        context.text(font, UiText.get("Blurred Background", "Rozmyte tło"),
                left + 12, contentTop + 61, AdvancedSettingsLayout.toggleColor(settings.menuBackground));
        context.text(font, UiText.get("Cross-dimensional", "Między wymiarami"),
                left + 12, contentTop + 86, AdvancedSettingsLayout.toggleColor(settings.crossDimensionWaypoints));
        context.text(font, UiText.get("Scale", "Skala"), left + 12, contentTop + 111, 0xFFFFFFFF);
        context.text(font, UiText.get("Default Text", "Domyślny tekst"), left + 12, contentTop + 136, 0xFFFFFFFF);
        context.text(font, UiText.get("Default Background", "Domyślne tło"), left + 12, contentTop + 161, 0xFFFFFFFF);
        context.text(font, UiText.get("Marker Tint (%)", "Zabarwienie znacznika (%)"),
                left + 12, contentTop + 186, 0xFFFFFFFF);
        context.text(font, UiText.get("Match Text To Border", "Dopasuj tekst do obramowania"),
                left + 12, contentTop + 211, AdvancedSettingsLayout.toggleColor(settings.matchTextToBorder));
        context.text(font, UiText.get("Waypoint Grouping", "Grupowanie waypointów"),
                left + 12, contentTop + 236, AdvancedSettingsLayout.toggleColor(settings.smartWaypoints));
        context.text(font, UiText.get("Grouping Distance", "Odległość grupowania"),
                left + 12, contentTop + 261, 0xFFFFFFFF);
        context.text(font, UiText.get("Meters Only", "Tylko metry"),
                left + 12, contentTop + 286, AdvancedSettingsLayout.toggleColor(settings.metersOnly));
        context.text(font, UiText.get("Shaders", "Shadery"),
                left + 12, contentTop + 311, 0xFFFFFFFF);
        for (ScrollEntry entry : scrollWidgets) {
            if (GuiAccess.visible(entry.widget)) GuiAccess.draw(entry.widget, context, mouseX, mouseY, delta);
        }
        context.disableScissor();
        for (AbstractWidget widget : fixedWidgets) GuiAccess.draw(widget, context, mouseX, mouseY, delta);
        WaypointSettingsScreen.drawLargeTitle(context, font, title, width / 2.0f, TOP + 7.0f);
        drawScrollbar(context, mouseX, mouseY);
    }

    private void drawScrollbar(GuiGraphicsExtractor context, int mouseX, int mouseY) {
        if (maxScroll() == 0) return;
        int x = right - 7;
        int top = viewportTop();
        int bottom = viewportBottom();
        context.fill(x + 1, top, x + 3, bottom, SCROLL_TRACK);
        int thumbTop = scrollbarThumbTop();
        int thumbBottom = thumbTop + scrollbarThumbHeight();
        int color = mouseX >= x && mouseX < x + 4 && mouseY >= thumbTop && mouseY < thumbBottom
                ? SCROLL_THUMB_HOVERED : SCROLL_THUMB;
        context.fill(x + 1, thumbTop, x + 3, thumbBottom, color);
        if (thumbBottom - thumbTop > 2) context.fill(x, thumbTop + 1, x + 4, thumbBottom - 1, color);
    }

    private int scrollbarThumbHeight() {
        int viewportHeight = viewportBottom() - viewportTop();
        return Math.min(viewportHeight, Math.max(24, viewportHeight * viewportHeight / CONTENT_HEIGHT));
    }

    private int scrollbarThumbTop() {
        int travel = viewportBottom() - viewportTop() - scrollbarThumbHeight();
        if (maxScroll() == 0) return viewportTop();
        return viewportTop() + (int)Math.round(travel * scrollOffset / maxScroll());
    }

    @Override public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (mouseX >= left && mouseX < right && mouseY >= viewportTop() && mouseY < viewportBottom()) {
            setScroll(scrollOffset - verticalAmount * SCROLL_STEP);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    @Override public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubled) {
        double mouseX = event.x(), mouseY = event.y();
        int button = event.button();
        if (button == InputConstants.MOUSE_BUTTON_LEFT && maxScroll() > 0 && mouseX >= right - 9 && mouseX < right - 1
                && mouseY >= viewportTop() && mouseY < viewportBottom()) {
            int thumbTop = scrollbarThumbTop();
            int thumbBottom = thumbTop + scrollbarThumbHeight();
            if (mouseY >= thumbTop && mouseY < thumbBottom) {
                scrollbarGrabOffset = mouseY - thumbTop;
            } else {
                scrollbarGrabOffset = scrollbarThumbHeight() / 2.0;
                scrollFromMouse(mouseY);
            }
            draggingScrollbar = true;
            return true;
        }
        if (mouseY < viewportTop() || mouseY >= viewportBottom()) {
            for (ScrollEntry entry : scrollWidgets) GuiAccess.setVisible(entry.widget, false);
            boolean handled = super.mouseClicked(event, doubled);
            setScroll(scrollOffset);
            return handled;
        }
        return super.mouseClicked(event, doubled);
    }

    @Override public boolean mouseDragged(net.minecraft.client.input.MouseButtonEvent event, double deltaX, double deltaY) {
        double mouseX = event.x(), mouseY = event.y();
        int button = event.button();
        if (button == InputConstants.MOUSE_BUTTON_LEFT && draggingScrollbar) {
            scrollFromMouse(mouseY);
            return true;
        }
        return super.mouseDragged(event, deltaX, deltaY);
    }

    @Override public boolean mouseReleased(net.minecraft.client.input.MouseButtonEvent event) {
        double mouseX = event.x(), mouseY = event.y();
        int button = event.button();
        if (button == InputConstants.MOUSE_BUTTON_LEFT && draggingScrollbar) {
            draggingScrollbar = false;
            return true;
        }
        return super.mouseReleased(event);
    }

    private void scrollFromMouse(double mouseY) {
        int travel = viewportBottom() - viewportTop() - scrollbarThumbHeight();
        if (travel <= 0) return;
        double position = mouseY - viewportTop() - scrollbarGrabOffset;
        setScroll(position / travel * maxScroll());
    }

    @Override public void drawBackground(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta) {
    }

    @Override public void onClose() {
        minecraft.gui.setScreen(settingsScreen);
    }

    private record ScrollEntry(AbstractWidget widget, int contentY) { }
}
