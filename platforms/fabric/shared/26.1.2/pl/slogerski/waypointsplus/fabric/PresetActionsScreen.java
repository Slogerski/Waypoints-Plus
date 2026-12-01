package pl.slogerski.waypointsplus.fabric;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;

final class PresetActionsScreen extends ScaledScreen {
    private final WaypointPreset preset;
    private final Runnable saveSettings;
    private final Runnable onDefault;
    private final Runnable onClose;
    private int left, top, panelWidth;
    private boolean failed;

    PresetActionsScreen(WaypointPreset preset, Runnable saveSettings, Runnable onDefault, Runnable onClose) {
        super(Component.literal(UiText.get("What would you like to do?", "Co chcesz zrobić?")));
        this.preset = preset;
        this.saveSettings = saveSettings;
        this.onDefault = onDefault;
        this.onClose = onClose;
    }

    @Override protected void init() {
        configureScale();
        panelWidth = Math.min(314, width - 16);
        left = (width - panelWidth) / 2;
        top = (height - 150) / 2;
        int buttonX = left + 14, buttonWidth = panelWidth - 28;
        String favorite = preset.favorite ? UiText.get("Remove from Favorites", "Usuń z ulubionych")
                : UiText.get("Add to Favorites", "Dodaj do ulubionych");
        addRenderableWidget(Button.builder(Component.literal(favorite), button -> {
            if (PresetPreferences.toggleFavorite(preset, saveSettings)) onClose();
            else failed = true;
        }).pos(buttonX, top + 44).size(buttonWidth, 20).build());
        var settings = WaypointsPlusClient.config().settings();
        boolean current = preset.id.equals(PresetPreferences.defaultId(settings));
        String setDefault = current ? UiText.get("Already the Default Preset", "Już jest domyślnym szablonem")
                : UiText.get("Set Preset as Default", "Ustaw szablon jako domyślny");
        addRenderableWidget(Button.builder(Component.literal(setDefault), button -> {
            if (PresetPreferences.setDefault(preset.id, settings, saveSettings)) {
                onDefault.run();
                onClose();
            } else failed = true;
        }).pos(buttonX, top + 69).size(buttonWidth, 20).build()).active = !current;
        addRenderableWidget(Button.builder(Component.literal(UiText.get("Cancel", "Anuluj")), button -> onClose())
                .pos(width / 2 - 46, top + 117).size(92, 20).build());
    }

    @Override protected void extractContent(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta) {
        GuiPalette.panel(context, left, top, left + panelWidth, top + 150);
        context.centeredText(font, title, width / 2, top + 11, 0xFFE0E0E0);
        context.centeredText(font, font.plainSubstrByWidth(preset.displayName(), panelWidth - 28), width / 2, top + 27, 0xFFCEB36F);
        String hint = failed ? UiText.get("Could not save the preset preference.", "Nie udało się zapisać ustawienia.")
                : UiText.get("Applies to new waypoints only.", "Dotyczy tylko nowych waypointów.");
        context.centeredText(font, hint, width / 2, top + 98, failed ? 0xFFFFA0A0 : 0xFFAAAAAA);
        super.extractContent(context, mouseX, mouseY, delta);
    }

    @Override public void onClose() { onClose.run(); }
}
