package pl.slogerski.waypointsplus.fabric;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.network.chat.Component;
import pl.slogerski.waypointsplus.core.AdvancedSettingsLayout;

import java.util.function.IntConsumer;

final class ShaderSettingsScreen extends ScaledScreen {
    private final Runnable back;
    private final WaypointSettingsScreen settingsScreen;
    private static final int TOP = 4;
    private int left, right;
    private Button save;
    private AbstractSliderButton intensity, radius, distance;

    ShaderSettingsScreen(Runnable back, WaypointSettingsScreen settingsScreen) {
        super(Component.literal(UiText.get("Shader Settings", "Ustawienia shaderów")));
        this.back = back;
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
        Button mode = addRenderableWidget(Button.builder(modeLabel(settings.shaderMode), button -> {
            settings.shaderMode = switch (settings.shaderMode) {
                case AUTO -> WaypointSettings.ShaderMode.OVERLAY;
                case OVERLAY -> WaypointSettings.ShaderMode.INTEGRATED;
                case INTEGRATED -> WaypointSettings.ShaderMode.AUTO;
            };
            button.setMessage(modeLabel(settings.shaderMode));
            dirty();
        }).pos(right - 112, TOP + 44).size(102, 18).build());
        mode.setTooltip(Tooltip.create(Component.literal(UiText.get(
                "Auto and Overlay draw waypoints after world shaders. Integrated uses the shader pack's world rendering.",
                "Auto i Nakładka rysują waypointy po shaderach świata. Zintegrowany używa renderu świata shaderpacka."))));
        addRenderableWidget(Button.builder(toggleLabel(settings.waypointGlow), button -> {
            settings.waypointGlow = !settings.waypointGlow;
            button.setMessage(toggleLabel(settings.waypointGlow));
            dirty();
            updateControls();
        }).pos(right - 92, TOP + 69).size(82, 18).build());
        intensity = slider(TOP + 94, 0, 100, settings.glowIntensity, "%", value -> settings.glowIntensity = value);
        radius = slider(TOP + 119, 1, 12, settings.glowRadius, " px", value -> settings.glowRadius = value);
        addRenderableWidget(Button.builder(toggleLabel(settings.laserGlow), button -> {
            settings.laserGlow = !settings.laserGlow;
            button.setMessage(toggleLabel(settings.laserGlow));
            dirty();
            updateControls();
        }).pos(right - 92, TOP + 144).size(82, 18).build());
        distance = slider(TOP + 169, 1, 1000, settings.glowDistance, " m", value -> settings.glowDistance = value);
        save = addRenderableWidget(Button.builder(saveLabel(), button -> {
            settingsScreen.saveAdvanced();
            updateControls();
        }).pos(left + 10, footerY).size(sideWidth, 20).build());
        addRenderableWidget(Button.builder(Component.literal(UiText.get("Reset Settings", "Resetuj ustawienia")), button -> {
            settings.resetShaders();
            settingsScreen.markDirty();
            rebuildWidgets();
        }).pos(width / 2 - resetWidth / 2, footerY).size(resetWidth, 20).build());
        addRenderableWidget(Button.builder(Component.literal(UiText.get("Back", "Wróć")), button -> onClose())
                .pos(right - 10 - sideWidth, footerY).size(sideWidth, 20).build());
        updateControls();
    }

    private AbstractSliderButton slider(int y, int min, int max, int initial, String suffix, IntConsumer change) {
        return addRenderableWidget(new AbstractSliderButton(right - 92, y, 82, 18,
                Component.literal(initial + suffix), (initial - min) / (double) (max - min)) {
            private int current = initial;

            @Override protected void updateMessage() {
                setMessage(Component.literal(Math.round(min + value * (max - min)) + suffix));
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

    private Component saveLabel() {
        return Component.literal(settingsScreen.hasUnsavedChanges() ? UiText.get("Not Saved", "Niezapisane")
                : UiText.get("Saved", "Zapisano"));
    }

    private static Component toggleLabel(boolean enabled) { return Component.literal(enabled ? "ON" : "OFF"); }

    private static Component modeLabel(WaypointSettings.ShaderMode mode) {
        return Component.literal(switch (mode) {
            case AUTO -> "Auto";
            case OVERLAY -> UiText.get("Overlay", "Nakładka");
            case INTEGRATED -> UiText.get("Integrated", "Zintegrowany");
        });
    }

    @Override protected void extractContent(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta) {
        WaypointSettingsScreen.drawLargeTitle(context, font, title, width / 2.0f, TOP + 7);
        WaypointSettings settings = WaypointsPlusClient.config().settings();
        label(context, 44, "Render Mode", "Tryb renderowania", 0xFFFFFFFF);
        label(context, 69, "Waypoint Glow", "Poświata waypointów", AdvancedSettingsLayout.toggleColor(settings.waypointGlow));
        label(context, 94, "Glow Intensity", "Siła poświaty", 0xFFFFFFFF);
        label(context, 119, "Glow Radius", "Promień poświaty", 0xFFFFFFFF);
        label(context, 144, "Laser Glow", "Poświata laserów", AdvancedSettingsLayout.toggleColor(settings.laserGlow));
        label(context, 169, "Glow Distance", "Odległość poświaty", 0xFFFFFFFF);
        super.extractContent(context, mouseX, mouseY, delta);
    }

    private void label(GuiGraphicsExtractor context, int y, String en, String pl, int color) {
        context.text(font, UiText.get(en, pl), left + 12, TOP + y + 5, color);
        if (y < 169) context.fill(left + 10, TOP + y + 20, right - 10, TOP + y + 21, AdvancedSettingsLayout.SEPARATOR_COLOR);
    }

    @Override public void onClose() { back.run(); }
}
