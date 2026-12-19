package pl.slogerski.waypointsplus.fabric;

import it.unimi.dsi.fastutil.booleans.BooleanConsumer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import pl.slogerski.waypointsplus.core.UiRenderBudget;

abstract class WaypointScreen extends Screen {
    WaypointScreen(Component title) { super(title); }

    @Override public final void extractRenderState(GuiGraphicsExtractor graphics) {
        drawScreen(graphics, graphics.mouseX(), graphics.mouseY(), graphics.partialTicks());
    }

    @Override public final void extractBackground(GuiGraphicsExtractor graphics) {
        drawBackground(graphics, graphics.mouseX(), graphics.mouseY(), graphics.partialTicks());
    }

    protected void drawScreen(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        super.extractRenderState(graphics);
    }

    protected void drawBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        super.extractBackground(graphics);
    }

    static ConfirmScreen confirm(BooleanConsumer action, Component title, Component message) {
        return new ConfirmScreen(action, title, message) {
            @Override public void extractBackground(GuiGraphicsExtractor graphics) {
                if (UiRenderBudget.shouldRenderBlur(this, width, height, WaypointsPlusClient.config().settings().menuBackground)) {
                    super.extractBackground(graphics);
                }
            }
        };
    }
}
