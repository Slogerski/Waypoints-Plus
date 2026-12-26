package pl.slogerski.waypointsplus.fabric;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.util.Identifier;

final class WaypointShaderLayers {
    private static final RenderLayer PANEL = create(false);
    private static final RenderLayer BEAM = create(true);

    private WaypointShaderLayers() { }

    static RenderLayer panel() { return PANEL; }
    static RenderLayer beam() { return BEAM; }

    private static RenderLayer create(boolean beam) {
        String name = beam ? "shader_beam" : "shader_panel";
        Identifier shader = Identifier.of("waypointsplus", "core/waypoint_color");
        RenderPipeline pipeline = RenderPipelines.register(RenderPipeline.builder(RenderPipelines.POSITION_COLOR_SNIPPET)
                .withLocation(Identifier.of("waypointsplus", "pipeline/" + name))
                .withVertexShader(shader).withFragmentShader(shader)
                .withVertexFormat(beam ? VertexFormats.POSITION_COLOR_TEXTURE_LIGHT_NORMAL : VertexFormats.POSITION_COLOR_LIGHT,
                        VertexFormat.DrawMode.QUADS)
                .withBlend(BlendFunction.TRANSLUCENT).withCull(false)
                .withDepthTestFunction(beam ? DepthTestFunction.LEQUAL_DEPTH_TEST : DepthTestFunction.NO_DEPTH_TEST)
                .withDepthWrite(false).build());
        return RenderLayer.of("waypointsplus_" + name, 786432, false, false, pipeline,
                RenderLayer.MultiPhaseParameters.builder().build(false));
    }
}
