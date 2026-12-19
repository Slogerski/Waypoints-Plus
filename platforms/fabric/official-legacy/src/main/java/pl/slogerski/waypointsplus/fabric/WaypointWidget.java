package pl.slogerski.waypointsplus.fabric;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.network.chat.Component;

abstract class WaypointWidget extends AbstractWidget {
    WaypointWidget(int x, int y, int width, int height, Component label) {
        super(x, y, width, height, label);
    }

    @Override protected final void extractWidgetRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        drawWidget(graphics, mouseX, mouseY, delta);
    }

    protected abstract void drawWidget(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta);
}
