package pl.slogerski.waypointsplus.fabric;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gl.UniformType;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderSetup;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.util.Identifier;

final class WaypointShaderLayers {
    private static final RenderLayer BEAM = createBeam();

    private WaypointShaderLayers() { }

    static RenderLayer beam() { return BEAM; }

    private static RenderLayer createBeam() {
        Identifier shader = Identifier.of("waypointsplus", "core/waypoint_color");
        RenderPipeline pipeline = RenderPipelines.register(RenderPipeline.builder()
                .withLocation(Identifier.of("waypointsplus", "pipeline/shader_beam"))
                .withVertexShader(shader).withFragmentShader(shader)
                .withUniform("DynamicTransforms", UniformType.UNIFORM_BUFFER)
                .withUniform("Projection", UniformType.UNIFORM_BUFFER)
                .withVertexFormat(VertexFormats.POSITION_COLOR_TEXTURE_LIGHT_NORMAL, VertexFormat.DrawMode.QUADS)
                .withBlend(BlendFunction.TRANSLUCENT).withCull(false)
                .withDepthTestFunction(DepthTestFunction.LEQUAL_DEPTH_TEST)
                .withDepthWrite(false).build());
        return RenderLayer.of("waypointsplus_shader_beam", RenderSetup.builder(pipeline).expectedBufferSize(786432).build());
    }
}
