package pl.slogerski.waypointsplus.fabric;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.tooltip.Tooltip;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.text.Text;
import net.minecraft.util.Util;

import pl.slogerski.waypointsplus.core.AdvancedSettingsLayout;

import java.util.ArrayList;
import java.util.List;

final class AdvancedSettingsScreen extends Screen {
    private static final int CONTENT_HEIGHT = 330;
    private static final int SCROLL_STEP = 18;
    private static final int SCROLL_TRACK = 0x805A5A5A;
    private static final int SCROLL_THUMB = 0xFF969696;
    private static final int SCROLL_THUMB_HOVERED = 0xFFB8B8B8;
    private static final int SEPARATOR_COLOR = AdvancedSettingsLayout.SEPARATOR_COLOR;

    private final WaypointSettingsScreen settingsScreen;
    private final List<ScrollEntry> scrollWidgets = new ArrayList<>();
    private final List<ClickableWidget> fixedWidgets = new ArrayList<>();
    private ButtonWidget saveButton;
    private TextFieldWidget scale;
    private TextFieldWidget textColor;
    private TextFieldWidget backgroundColor;
    private TextFieldWidget markerTint;
    private TextFieldWidget smartDistance;
    private int left, right, footerY;
    private static final int TOP = 4;
    private double scrollOffset;
    private boolean draggingScrollbar;
    private double scrollbarGrabOffset;

    AdvancedSettingsScreen(WaypointSettingsScreen settingsScreen) {
        super(Text.literal(UiText.get("Advanced Settings", "Ustawienia zaawansowane")));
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
        scrollChild(ButtonWidget.builder(Text.literal(UiText.get("Open", "Otwórz")),
                button -> client.setScreen(new WaypointPresetsScreen(this)))
                .dimensions(right - 92, 0, 82, 18).build(), 6);
        scrollChild(ButtonWidget.builder(Text.literal(settings.deathWaypoints ? "ON" : "OFF"),
                button -> {
                    settings.deathWaypoints = !settings.deathWaypoints;
                    button.setMessage(Text.literal(settings.deathWaypoints ? "ON" : "OFF"));
                    markDirty();
                })
                .dimensions(right - 92, 0, 82, 18).build(), 31);
        scrollChild(ButtonWidget.builder(Text.literal(settings.menuBackground ? "ON" : "OFF"),
                button -> toggleMenuBackground(button))
                .dimensions(right - 92, 0, 82, 18).build(), 56);
        scrollChild(ButtonWidget.builder(Text.literal(settings.crossDimensionWaypoints ? "ON" : "OFF"),
                button -> toggleCrossDimensionWaypoints(button))
                .dimensions(right - 92, 0, 82, 18).build(), 81);
        scale = field(right - 92, 106, 82, String.valueOf(settings.scale), "Scale");
        scale.setMaxLength(5);
        scale.setChangedListener(value -> applyScale());
        textColor = field(right - 92, 131, 82, String.format("%08X", settings.textArgb), "Text");
        textColor.setMaxLength(9);
        textColor.setChangedListener(value -> applyArgb(value, true));
        backgroundColor = field(right - 92, 156, 82, String.format("%08X", settings.backgroundArgb), "Background");
        backgroundColor.setMaxLength(9);
        backgroundColor.setChangedListener(value -> applyArgb(value, false));
        markerTint = new TextFieldWidget(textRenderer, right - 87, 0, 72, 10,
                Text.literal(UiText.get("Marker Tint", "Zabarwienie znacznika")));
        markerTint.setDrawsBackground(false);
        markerTint.setMaxLength(3);
        markerTint.setTextPredicate(AdvancedSettingsScreen::isValidTint);
        markerTint.setText(Integer.toString(settings.markerTintPercent));
        markerTint.setChangedListener(value -> applyMarkerTint());
        scrollChild(markerTint, 186);
        scrollChild(ButtonWidget.builder(Text.literal(UiText.get("Palette", "Paleta")),
                button -> openColorPicker(true))
                .dimensions(right - 162, 0, 64, 18).build(), 131);
        scrollChild(ButtonWidget.builder(Text.literal(UiText.get("Palette", "Paleta")),
                button -> openColorPicker(false))
                .dimensions(right - 162, 0, 64, 18).build(), 156);
        scrollChild(ButtonWidget.builder(Text.literal(settings.matchTextToBorder ? "ON" : "OFF"),
                button -> toggleTextBorderMatch(button))
                .dimensions(right - 92, 0, 82, 18).build(), 206);
        scrollChild(ButtonWidget.builder(Text.literal(settings.smartWaypoints ? "ON" : "OFF"), button -> {
            settings.smartWaypoints = !settings.smartWaypoints;
            button.setMessage(Text.literal(settings.smartWaypoints ? "ON" : "OFF"));
            markDirty();
        }).dimensions(right - 92, 0, 82, 18).tooltip(Tooltip.of(Text.literal(UiText.get(
                "Group 3 or more overlapping waypoints beyond Grouping Distance.",
                "Grupuj co najmniej 3 nakładające się waypointy powyżej odległości grupowania.")))).build(), 231);
        smartDistance = field(right - 92, 256, 82, Integer.toString(settings.smartDistance),
                UiText.get("Grouping Distance", "Odległość grupowania"));
        smartDistance.setMaxLength(6);
        smartDistance.setChangedListener(this::applySmartDistance);
        scrollChild(ButtonWidget.builder(Text.literal(settings.metersOnly ? "ON" : "OFF"), button -> {
            settings.metersOnly = !settings.metersOnly;
            button.setMessage(Text.literal(settings.metersOnly ? "ON" : "OFF"));
            markDirty();
        }).dimensions(right - 92, 0, 82, 18).build(), 281);
        scrollChild(ButtonWidget.builder(Text.literal(UiText.get("Shader Settings", "Ustawienia shaderów")),
                button -> client.setScreen(new ShaderSettingsScreen(this, settingsScreen)))
                .dimensions(right - 130, 0, 120, 18).build(), 306);
        fixedChild(ButtonWidget.builder(Text.literal(UiText.get("Reset Settings", "Resetuj ustawienia")),
                button -> resetSettings())
                .dimensions(width / 2 - resetWidth / 2, footerY, resetWidth, 20).build());
        saveButton = fixedChild(ButtonWidget.builder(saveLabel(), button -> save())
                .dimensions(left + 10, footerY, sideWidth, 20).build());
        saveButton.active = settingsScreen.hasUnsavedChanges();
        fixedChild(ButtonWidget.builder(Text.literal(UiText.get("Back", "Wróć")), button -> close())
                .dimensions(right - 10 - sideWidth, footerY, sideWidth, 20).build());
        fixedChild(ButtonWidget.builder(Text.literal("?"), button -> {
            String language = "pl".equals(settings.language) ? "pl" : "en";
            Util.getOperatingSystem().open("https://slogerski.github.io/Waypoints-Plus/?lang="
                    + language + "#settings");
        }).dimensions(right - 19, TOP + 5, 14, 14).build());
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

    private TextFieldWidget field(int x, int contentY, int width, String value, String hint) {
        TextFieldWidget field = new TextFieldWidget(textRenderer, x + 5, 0, width - 10, 10, Text.literal(hint));
        field.setDrawsBackground(false);
        field.setText(value);
        scrollChild(field, contentY + 5);
        return field;
    }

    private <T extends ClickableWidget> T scrollChild(T widget, int contentY) {
        addDrawableChild(widget);
        scrollWidgets.add(new ScrollEntry(widget, contentY));
        return widget;
    }

    private <T extends ClickableWidget> T fixedChild(T widget) {
        addDrawableChild(widget);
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
            entry.widget.visible = entry.widget.getY() + entry.widget.getHeight() > viewportTop
                    && entry.widget.getY() < viewportBottom();
        }
    }

    private void applyScale() {
        if (scale == null || scale.getText().isEmpty()) return;
        try {
            float value = Math.max(0.25f, Math.min(4.0f, Float.parseFloat(scale.getText().replace(',', '.'))));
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
        if (markerTint == null || markerTint.getText().isEmpty()) return;
        try {
            int value = Math.max(0, Math.min(100, Integer.parseInt(markerTint.getText())));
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
        client.setScreen(new AdvancedSettingsScreen(settingsScreen));
    }

    private static boolean isValidTint(String value) {
        if (value.isEmpty()) return true;
        try {
            return Integer.parseInt(value) <= 100;
        } catch (NumberFormatException ignored) {
            return false;
        }
    }

    private void toggleMenuBackground(ButtonWidget button) {
        WaypointSettings settings = WaypointsPlusClient.config().settings();
        settings.menuBackground = !settings.menuBackground;
        button.setMessage(Text.literal(settings.menuBackground ? "ON" : "OFF"));
        markDirty();
    }

    private void toggleCrossDimensionWaypoints(ButtonWidget button) {
        WaypointSettings settings = WaypointsPlusClient.config().settings();
        settings.crossDimensionWaypoints = !settings.crossDimensionWaypoints;
        button.setMessage(Text.literal(settings.crossDimensionWaypoints ? "ON" : "OFF"));
        markDirty();
    }

    private void toggleTextBorderMatch(ButtonWidget button) {
        WaypointSettings settings = WaypointsPlusClient.config().settings();
        settings.matchTextToBorder = !settings.matchTextToBorder;
        button.setMessage(Text.literal(settings.matchTextToBorder ? "ON" : "OFF"));
        markDirty();
    }

    private void openColorPicker(boolean text) {
        WaypointSettings settings = WaypointsPlusClient.config().settings();
        int color = text ? settings.textArgb : settings.backgroundArgb;
        client.setScreen(new ColorPickerScreen(this, String.format("%08X", color),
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
                textColor.setText(String.format("%08X", color));
            } else {
                settings.backgroundArgb = color;
                backgroundColor.setText(String.format("%08X", color));
            }
            markDirty();
        } catch (NumberFormatException ignored) { }
    }

    private Text saveLabel() {
        return Text.literal(settingsScreen.hasUnsavedChanges()
                ? UiText.get("Not Saved", "Niezapisane")
                : UiText.get("Saved", "Zapisano"));
    }

    @Override public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        if (pl.slogerski.waypointsplus.core.UiRenderBudget.shouldRenderBlur(this, width, height,
                WaypointsPlusClient.config().settings().menuBackground)) {
            super.renderBackground(context, mouseX, mouseY, delta);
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
        context.drawTextWithShadow(textRenderer, UiText.get("Presets", "Szablony"),
                left + 12, contentTop + 11, 0xFFFFFFFF);
        context.drawTextWithShadow(textRenderer, UiText.get("Death Waypoints", "Waypointy śmierci"),
                left + 12, contentTop + 36, AdvancedSettingsLayout.toggleColor(settings.deathWaypoints));
        context.drawTextWithShadow(textRenderer, UiText.get("Blurred Background", "Rozmyte tło"),
                left + 12, contentTop + 61, AdvancedSettingsLayout.toggleColor(settings.menuBackground));
        context.drawTextWithShadow(textRenderer, UiText.get("Cross-dimensional", "Między wymiarami"),
                left + 12, contentTop + 86, AdvancedSettingsLayout.toggleColor(settings.crossDimensionWaypoints));
        context.drawTextWithShadow(textRenderer, UiText.get("Scale", "Skala"), left + 12, contentTop + 111, 0xFFFFFFFF);
        context.drawTextWithShadow(textRenderer, UiText.get("Default Text", "Domyślny tekst"), left + 12, contentTop + 136, 0xFFFFFFFF);
        context.drawTextWithShadow(textRenderer, UiText.get("Default Background", "Domyślne tło"), left + 12, contentTop + 161, 0xFFFFFFFF);
        context.drawTextWithShadow(textRenderer, UiText.get("Marker Tint (%)", "Zabarwienie znacznika (%)"),
                left + 12, contentTop + 186, 0xFFFFFFFF);
        context.drawTextWithShadow(textRenderer, UiText.get("Match Text To Border", "Dopasuj tekst do obramowania"),
                left + 12, contentTop + 211, AdvancedSettingsLayout.toggleColor(settings.matchTextToBorder));
        context.drawTextWithShadow(textRenderer, UiText.get("Waypoint Grouping", "Grupowanie waypointów"),
                left + 12, contentTop + 236, AdvancedSettingsLayout.toggleColor(settings.smartWaypoints));
        context.drawTextWithShadow(textRenderer, UiText.get("Grouping Distance", "Odległość grupowania"),
                left + 12, contentTop + 261, 0xFFFFFFFF);
        context.drawTextWithShadow(textRenderer, UiText.get("Meters Only", "Tylko metry"),
                left + 12, contentTop + 286, AdvancedSettingsLayout.toggleColor(settings.metersOnly));
        context.drawTextWithShadow(textRenderer, UiText.get("Shaders", "Shadery"),
                left + 12, contentTop + 311, 0xFFFFFFFF);
        for (ScrollEntry entry : scrollWidgets) {
            if (entry.widget.visible) entry.widget.render(context, mouseX, mouseY, delta);
        }
        context.disableScissor();
        for (ClickableWidget widget : fixedWidgets) widget.render(context, mouseX, mouseY, delta);
        WaypointSettingsScreen.drawLargeTitle(context, textRenderer, title, width / 2.0f, TOP + 7.0f);
        drawScrollbar(context, mouseX, mouseY);
    }

    private void drawScrollbar(DrawContext context, int mouseX, int mouseY) {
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

    @Override public boolean mouseClicked(net.minecraft.client.gui.Click event, boolean doubled) {
        double mouseX = event.x(), mouseY = event.y();
        int button = event.button();
        if (button == 0 && maxScroll() > 0 && mouseX >= right - 9 && mouseX < right - 1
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
            for (ScrollEntry entry : scrollWidgets) entry.widget.visible = false;
            boolean handled = super.mouseClicked(event, doubled);
            setScroll(scrollOffset);
            return handled;
        }
        return super.mouseClicked(event, doubled);
    }

    @Override public boolean mouseDragged(net.minecraft.client.gui.Click event, double deltaX, double deltaY) {
        double mouseX = event.x(), mouseY = event.y();
        int button = event.button();
        if (button == 0 && draggingScrollbar) {
            scrollFromMouse(mouseY);
            return true;
        }
        return super.mouseDragged(event, deltaX, deltaY);
    }

    @Override public boolean mouseReleased(net.minecraft.client.gui.Click event) {
        double mouseX = event.x(), mouseY = event.y();
        int button = event.button();
        if (button == 0 && draggingScrollbar) {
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

    @Override public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
    }

    @Override public void close() {
        client.setScreen(settingsScreen);
    }

    private record ScrollEntry(ClickableWidget widget, int contentY) { }
}
