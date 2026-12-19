package pl.slogerski.waypointsplus.fabric;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.resources.Identifier;
import net.minecraft.client.renderer.RenderPipelines;

final class GuiAccess {
    private GuiAccess() { }

    static void blit(GuiGraphicsExtractor graphics, Identifier id, int x, int y, float u, float v,
                     int width, int height, int sourceWidth, int sourceHeight, int textureWidth, int textureHeight) {
        blit(graphics, id, x, y, u, v, width, height, sourceWidth, sourceHeight, textureWidth, textureHeight, 0xFFFFFFFF);
    }

    static void blit(GuiGraphicsExtractor graphics, Identifier id, int x, int y, float u, float v,
                     int width, int height, int sourceWidth, int sourceHeight, int textureWidth, int textureHeight,
                     int color) {
        graphics.blit(RenderPipelines.GUI_TEXTURED, id, x, y, u, v, width, height,
                sourceWidth, sourceHeight, textureWidth, textureHeight, color);
    }

    static void draw(AbstractWidget widget, GuiGraphicsExtractor graphics, int x, int y, float delta) {
        widget.extractRenderState(graphics, x, y, delta);
    }

    static boolean visible(AbstractWidget widget) { return widget.visible; }

    static void setVisible(AbstractWidget widget, boolean visible) { widget.visible = visible; }

    static void withMouse(GuiGraphicsExtractor graphics, int x, int y, Runnable draw) { draw.run(); }
}
