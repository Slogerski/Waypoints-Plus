package pl.slogerski.waypointsplus.fabric;

import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;

final class RecoveryScreen extends ScaledScreen {
    private final RecoveryPrompt prompt;
    private final Runnable exit;
    private int left, top, panelWidth;
    private List<String> lines;

    RecoveryScreen(DataBackups.Problem problem, Runnable exit) {
        super(Component.literal(RecoveryPrompt.title(problem)));
        this.prompt = new RecoveryPrompt(problem);
        this.exit = exit;
    }

    @Override protected void init() {
        configureScale();
        panelWidth = Math.min(330, width - 16);
        left = (width - panelWidth) / 2;
        top = (height - prompt.height()) / 2;
        lines = prompt.lines();
        for (var option : prompt.options()) {
            addRenderableWidget(Button.builder(Component.literal(option.label()), button -> {
                if (option.select().getAsBoolean()) {
                    onClose();
                } else {
                    clearWidgets();
                    init();
                }
            }).pos(left + 14, top + option.y()).size(panelWidth - 28, 20).build());
        }
    }

    @Override protected void extractContent(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta) {
        GuiPalette.panel(context, left, top, left + panelWidth, top + prompt.height());
        context.centeredText(font, title, width / 2, top + 11, 0xFFFF5555);
        context.centeredText(font, font.plainSubstrByWidth(prompt.fileName(), panelWidth - 20), width / 2, top + 26, 0xFFFFFF55);
        for (int i = 0; i < lines.size(); i++) {
            context.centeredText(font, lines.get(i), width / 2, top + 42 + i * 13,
                    prompt.warning() && i < 2 ? 0xFFFFAAAA : 0xFFE0E0E0);
        }
        super.extractContent(context, mouseX, mouseY, delta);
    }

    @Override public void onClose() { exit.run(); }
}
