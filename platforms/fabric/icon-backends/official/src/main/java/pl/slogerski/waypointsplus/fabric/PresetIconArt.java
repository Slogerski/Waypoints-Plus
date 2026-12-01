package pl.slogerski.waypointsplus.fabric;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

final class PresetIconArt {
    private final ItemStack item;
    private final Identifier texture;
    private final int size;

    PresetIconArt(String id) {
        PresetIcons.Entry icon = PresetIcons.find(id);
        texture = findTexture(icon);
        if (texture != null) {
            item = ItemStack.EMPTY;
            size = icon.size();
        } else {
            id = WaypointPreset.displayItem(id);
            item = new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.parse(id)));
            size = 0;
        }
    }

    static Identifier findTexture(PresetIcons.Entry icon) {
        if (icon == null) return null;
        Identifier id = Identifier.parse(icon.texture());
        return Minecraft.getInstance().getResourceManager().getResource(id).isPresent() ? id : null;
    }

    void draw(GuiGraphicsExtractor context, int x, int y) {
        if (texture == null) context.item(item, x, y);
        else context.blit(RenderPipelines.GUI_TEXTURED, texture, x, y, 0f, 0f, 16, 16, size, size, size, size);
    }
}
