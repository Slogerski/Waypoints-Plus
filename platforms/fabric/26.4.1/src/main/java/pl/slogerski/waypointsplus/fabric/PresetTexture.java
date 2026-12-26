package pl.slogerski.waypointsplus.fabric;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

import net.minecraft.client.renderer.texture.TextureContents;
import net.minecraft.client.renderer.texture.TextureProvider2d;
import net.minecraft.server.packs.resources.ResourceManager;

final class PresetTexture extends TextureProvider2d {
    private final int width, height;
    private final int[] pixels;

    private PresetTexture(NativeImage image) {
        width = image.getWidth();
        height = image.getHeight();
        pixels = image.getPixelsABGR();
    }

    static void register(Minecraft client, Identifier id, String label, NativeImage image) {
        try (image) {
            client.getTextureManager().registerProvider(id, new PresetTexture(image));
        }
    }

    @Override public TextureContents prepareState(ResourceManager manager, Identifier id) {
        NativeImage image = new NativeImage(width, height, false);
        try {
            for (int y = 0, index = 0; y < height; y++) {
                for (int x = 0; x < width; x++) image.setPixelABGR(x, y, pixels[index++]);
            }
            return new TextureContents(image, null);
        } catch (RuntimeException exception) {
            image.close();
            throw exception;
        }
    }
}
