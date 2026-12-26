package pl.slogerski.waypointsplus.fabric;

import java.util.List;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

final class RecoveryScreen extends ScaledScreen {
    private final RecoveryPrompt prompt;
    private final Runnable exit;
    private int left, top, panelWidth;
    private List<String> lines;

    RecoveryScreen(DataBackups.Problem problem, Runnable exit) {
        super(Text.literal(RecoveryPrompt.title(problem)));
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
            addDrawableChild(ButtonWidget.builder(Text.literal(option.label()), button -> {
                if (option.select().getAsBoolean()) {
                    close();
                } else {
                    clearChildren();
                    init();
                }
            }).dimensions(left + 14, top + option.y(), panelWidth - 28, 20).build());
        }
    }

    @Override protected void renderContent(DrawContext context, int mouseX, int mouseY, float delta) {
        GuiPalette.panel(context, left, top, left + panelWidth, top + prompt.height());
        context.drawCenteredTextWithShadow(textRenderer, title, width / 2, top + 11, 0xFFFF5555);
        context.drawCenteredTextWithShadow(textRenderer, textRenderer.trimToWidth(prompt.fileName(), panelWidth - 20), width / 2, top + 26, 0xFFFFFF55);
        for (int i = 0; i < lines.size(); i++) {
            context.drawCenteredTextWithShadow(textRenderer, lines.get(i), width / 2, top + 42 + i * 13,
                    prompt.warning() && i < 2 ? 0xFFFFAAAA : 0xFFE0E0E0);
        }
        super.renderContent(context, mouseX, mouseY, delta);
    }

    @Override public void close() { exit.run(); }
}
