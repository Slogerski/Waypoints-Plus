package pl.slogerski.waypointsplus.fabric;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;

abstract class WaypointEditBox extends EditBox {
    WaypointEditBox(Font font, int x, int y, int width, int height, Component label) {
        super(font, x, y, width, height, label);
    }

    @Override public final void extractWidgetRenderState(GuiGraphicsExtractor graphics) {
        drawWidget(graphics, graphics.mouseX(), graphics.mouseY(), graphics.partialTicks());
    }

    protected void drawWidget(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        super.extractWidgetRenderState(graphics);
    }
}
