package pl.slogerski.waypointsplus.fabric;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.tooltip.Tooltip;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.SliderWidget;
import net.minecraft.text.Text;
import pl.slogerski.waypointsplus.core.AdvancedSettingsLayout;

import java.util.function.IntConsumer;

final class ShaderSettingsScreen extends ScaledScreen {
    private final Screen parent;
    private final WaypointSettingsScreen settingsScreen;
    private static final int TOP = 4;
    private int left, right;
    private ButtonWidget save;
    private SliderWidget intensity, radius, distance;

    ShaderSettingsScreen(Screen parent, WaypointSettingsScreen settingsScreen) {
        super(Text.literal(UiText.get("Shader Settings", "Ustawienia shaderów")));
        this.parent = parent;
        this.settingsScreen = settingsScreen;
    }

    @Override protected void init() {
        configureScale();
        AdvancedSettingsLayout layout = AdvancedSettingsLayout.of(width, height);
        left = layout.left();
        right = layout.right();
        int sideWidth = layout.sideButtonWidth(), resetWidth = layout.resetWidth();
        int footerY = layout.footerY();
        WaypointSettings settings = WaypointsPlusClient.config().settings();
        ButtonWidget mode = addDrawableChild(ButtonWidget.builder(modeLabel(settings.shaderMode), button -> {
            settings.shaderMode = switch (settings.shaderMode) {
                case AUTO -> WaypointSettings.ShaderMode.OVERLAY;
                case OVERLAY -> WaypointSettings.ShaderMode.INTEGRATED;
                case INTEGRATED -> WaypointSettings.ShaderMode.AUTO;
            };
            button.setMessage(modeLabel(settings.shaderMode));
            dirty();
        }).dimensions(right - 112, TOP + 44, 102, 18).build());
        mode.setTooltip(Tooltip.of(Text.literal(UiText.get(
                "Auto and Overlay draw waypoints after world shaders. Integrated uses the shader pack's world rendering.",
                "Auto i Nakładka rysują waypointy po shaderach świata. Zintegrowany używa renderu świata shaderpacka."))));
        addDrawableChild(ButtonWidget.builder(toggleLabel(settings.waypointGlow), button -> {
            settings.waypointGlow = !settings.waypointGlow;
            button.setMessage(toggleLabel(settings.waypointGlow));
            dirty();
            updateControls();
        }).dimensions(right - 92, TOP + 69, 82, 18).build());
        intensity = slider(TOP + 94, 0, 100, settings.glowIntensity, "%", value -> settings.glowIntensity = value);
        radius = slider(TOP + 119, 1, 12, settings.glowRadius, " px", value -> settings.glowRadius = value);
        addDrawableChild(ButtonWidget.builder(toggleLabel(settings.laserGlow), button -> {
            settings.laserGlow = !settings.laserGlow;
            button.setMessage(toggleLabel(settings.laserGlow));
            dirty();
            updateControls();
        }).dimensions(right - 92, TOP + 144, 82, 18).build());
        distance = slider(TOP + 169, 1, 1000, settings.glowDistance, " m", value -> settings.glowDistance = value);
        save = addDrawableChild(ButtonWidget.builder(saveLabel(), button -> {
            settingsScreen.saveAdvanced();
            updateControls();
        }).dimensions(left + 10, footerY, sideWidth, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal(UiText.get("Reset Settings", "Resetuj ustawienia")), button -> {
            settings.resetShaders();
            settingsScreen.markDirty();
            clearAndInit();
        }).dimensions(width / 2 - resetWidth / 2, footerY, resetWidth, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal(UiText.get("Back", "Wróć")), button -> close())
                .dimensions(right - 10 - sideWidth, footerY, sideWidth, 20).build());
        updateControls();
    }

    private SliderWidget slider(int y, int min, int max, int initial, String suffix, IntConsumer change) {
        return addDrawableChild(new SliderWidget(right - 92, y, 82, 18,
                Text.literal(initial + suffix), (initial - min) / (double) (max - min)) {
            private int current = initial;

            @Override protected void updateMessage() {
                setMessage(Text.literal(Math.round(min + value * (max - min)) + suffix));
            }

            @Override protected void applyValue() {
                int next = (int) Math.round(min + value * (max - min));
                if (current == next) return;
                current = next;
                change.accept(next);
                dirty();
            }
        });
    }

    private void updateControls() {
        WaypointSettings settings = WaypointsPlusClient.config().settings();
        boolean glow = settings.waypointGlow || settings.laserGlow;
        intensity.active = radius.active = distance.active = glow;
        save.active = settingsScreen.hasUnsavedChanges();
        save.setMessage(saveLabel());
    }

    private void dirty() {
        settingsScreen.markDirty();
        if (save != null) {
            save.active = true;
            save.setMessage(saveLabel());
        }
    }

    private Text saveLabel() {
        return Text.literal(settingsScreen.hasUnsavedChanges() ? UiText.get("Not Saved", "Niezapisane")
                : UiText.get("Saved", "Zapisano"));
    }

    private static Text toggleLabel(boolean enabled) { return Text.literal(enabled ? "ON" : "OFF"); }

    private static Text modeLabel(WaypointSettings.ShaderMode mode) {
        return Text.literal(switch (mode) {
            case AUTO -> "Auto";
            case OVERLAY -> UiText.get("Overlay", "Nakładka");
            case INTEGRATED -> UiText.get("Integrated", "Zintegrowany");
        });
    }

    @Override protected void renderContent(DrawContext context, int mouseX, int mouseY, float delta) {
        WaypointSettingsScreen.drawLargeTitle(context, textRenderer, title, width / 2.0f, TOP + 7);
        WaypointSettings settings = WaypointsPlusClient.config().settings();
        label(context, 44, "Render Mode", "Tryb renderowania", 0xFFFFFFFF);
        label(context, 69, "Waypoint Glow", "Poświata waypointów", AdvancedSettingsLayout.toggleColor(settings.waypointGlow));
        label(context, 94, "Glow Intensity", "Siła poświaty", 0xFFFFFFFF);
        label(context, 119, "Glow Radius", "Promień poświaty", 0xFFFFFFFF);
        label(context, 144, "Laser Glow", "Poświata laserów", AdvancedSettingsLayout.toggleColor(settings.laserGlow));
        label(context, 169, "Glow Distance", "Odległość poświaty", 0xFFFFFFFF);
        super.renderContent(context, mouseX, mouseY, delta);
    }

    private void label(DrawContext context, int y, String en, String pl, int color) {
        context.drawTextWithShadow(textRenderer, UiText.get(en, pl), left + 12, TOP + y + 5, color);
        if (y < 169) context.fill(left + 10, TOP + y + 20, right - 10, TOP + y + 21, AdvancedSettingsLayout.SEPARATOR_COLOR);
    }

    @Override public void close() { client.setScreen(parent); }
}
