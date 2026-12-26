package pl.slogerski.waypointsplus.fabric;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;

final class WaypointOverlayLayer extends RenderLayer {
    static final RenderLayer PANEL = new WaypointOverlayLayer(false);
    static final RenderLayer BEAM = new WaypointOverlayLayer(true);

    private WaypointOverlayLayer(boolean beam) {
        super(beam ? "waypointsplus_overlay_beam" : "waypointsplus_overlay_panel",
                beam ? VertexFormats.POSITION_COLOR_TEXTURE_LIGHT_NORMAL : VertexFormats.POSITION_COLOR_LIGHT,
                VertexFormat.DrawMode.QUADS, 786432, false, false, () -> begin(beam), () -> end(beam));
    }

    private static void begin(boolean beam) {
        WaypointOverlayProgram.bind();
        RenderSystem.setShaderColor(1, 1, 1, 1);
        TRANSLUCENT_TRANSPARENCY.startDrawing();
        DISABLE_CULLING.startDrawing();
        if (beam) LEQUAL_DEPTH_TEST.startDrawing();
        else ALWAYS_DEPTH_TEST.startDrawing();
        COLOR_MASK.startDrawing();
    }

    private static void end(boolean beam) {
        COLOR_MASK.endDrawing();
        if (beam) LEQUAL_DEPTH_TEST.endDrawing();
        else ALWAYS_DEPTH_TEST.endDrawing();
        DISABLE_CULLING.endDrawing();
        TRANSLUCENT_TRANSPARENCY.endDrawing();
    }
}
