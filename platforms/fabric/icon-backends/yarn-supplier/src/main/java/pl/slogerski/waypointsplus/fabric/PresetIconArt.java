package pl.slogerski.waypointsplus.fabric;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;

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
            item = new ItemStack(Registries.ITEM.get(Identifier.tryParse(id)));
            size = 0;
        }
    }

    static Identifier findTexture(PresetIcons.Entry icon) {
        if (icon == null) return null;
        Identifier id = Identifier.tryParse(icon.texture());
        return MinecraftClient.getInstance().getResourceManager().getResource(id).isPresent() ? id : null;
    }

    void draw(DrawContext context, int x, int y) {
        if (texture == null) context.drawItem(item, x, y);
        else context.drawTexture(RenderPipelines.GUI_TEXTURED, texture, x, y, 0f, 0f, 16, 16, size, size, size, size);
    }
}
