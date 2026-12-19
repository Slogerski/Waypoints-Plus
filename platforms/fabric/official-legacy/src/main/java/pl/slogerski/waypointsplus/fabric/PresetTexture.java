package pl.slogerski.waypointsplus.fabric;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

import net.minecraft.client.renderer.texture.DynamicTexture;

final class PresetTexture {
    private PresetTexture() { }

    static void register(Minecraft client, Identifier id, String label, NativeImage image) {
        DynamicTexture texture = null;
        try {
            texture = new DynamicTexture(() -> label, image);
            client.getTextureManager().register(id, texture);
        } catch (RuntimeException exception) {
            if (texture == null) image.close();
            else texture.close();
            throw exception;
        }
    }
}
