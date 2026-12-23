package realclient.renderengine.render.pipeline;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.platform.DestFactor;
import com.mojang.blaze3d.platform.SourceFactor;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.gl.GpuSampler;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gl.UniformType;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.util.Identifier;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.util.OptionalInt;

public final class HandFirePipeline {
    private static final BlendFunction ADDITIVE_BLEND = new BlendFunction(
        SourceFactor.ONE, DestFactor.ONE, SourceFactor.ZERO, DestFactor.ONE
    );
    private static final RenderPipeline PIPELINE = RenderPipelines.register(
        RenderPipeline.builder(RenderPipelines.TRANSFORMS_AND_PROJECTION_SNIPPET)
            .withLocation(Identifier.of("realclient", "pipeline/hand_fire"))
            .withVertexShader(Identifier.of("realclient", "core/hand_fire"))
            .withFragmentShader(Identifier.of("realclient", "core/hand_fire"))
            .withVertexFormat(VertexFormats.EMPTY, VertexFormat.DrawMode.TRIANGLES)
            .withUniform("HandFireData", UniformType.UNIFORM_BUFFER)
            .withSampler("BlurSampler")
            .withSampler("MaskSampler")
            .withSampler("InfluenceSampler")
            .withBlend(ADDITIVE_BLEND)
            .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
            .withDepthWrite(false)
            .withCull(false)
            .build()
    );
    private static final Vector4f COLOR_MODULATOR = new Vector4f(1, 1, 1, 1);
    private static final Vector3f MODEL_OFFSET = new Vector3f();
    private static final Matrix4f TEXTURE_MATRIX = new Matrix4f();
    private static final int BUFFER_SIZE = 64;

    private final UniformBufferRing uniformBuffers =
        new UniformBufferRing("realclient:hand_fire_uniform", BUFFER_SIZE, 4);
    private GpuBuffer dummyVertexBuffer;
    private ByteBuffer dataBuffer;

    public void composite(
        GpuTextureView target, GpuTextureView smokeView, GpuTextureView mask,
        GpuTextureView influence,
        int width, int height, float time, float intensity,
        float red, float green, float blue, float alpha,
        float radius, float speed, float flameHeight, float softness,
        float blurRadius, float smoke, float activity
    ) {
        if (target == null || smokeView == null || mask == null || influence == null
                || width <= 0 || height <= 0) return;
        ensureInitialized();

        dataBuffer.clear();
        dataBuffer.putFloat(width).putFloat(height).putFloat(time).putFloat(intensity);
        dataBuffer.putFloat(red).putFloat(green).putFloat(blue).putFloat(alpha);
        dataBuffer.putFloat(radius).putFloat(speed).putFloat(flameHeight).putFloat(softness);
        dataBuffer.putFloat(blurRadius).putFloat(smoke).putFloat(activity).putFloat(0.0f);
        dataBuffer.flip();

        CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
        GpuBuffer uniformBuffer = uploadUniform(encoder);
        GpuBufferSlice transforms = RenderSystem.getDynamicUniforms().write(
            RenderSystem.getModelViewMatrix(), COLOR_MODULATOR, MODEL_OFFSET, TEXTURE_MATRIX
        );
        GpuSampler sampler = RenderSystem.getSamplerCache().get(FilterMode.LINEAR);
        GpuSampler nearest = RenderSystem.getSamplerCache().get(FilterMode.NEAREST);

        try (RenderPass pass = encoder.createRenderPass(() -> "realclient:hand_fire", target, OptionalInt.empty())) {
            pass.setPipeline(PIPELINE);
            pass.setVertexBuffer(0, dummyVertexBuffer);
            pass.bindTexture("BlurSampler", smokeView, sampler);
            pass.bindTexture("MaskSampler", mask, sampler);
            pass.bindTexture("InfluenceSampler", influence, nearest);
            RenderSystem.bindDefaultUniforms(pass);
            pass.setUniform("DynamicTransforms", transforms);
            pass.setUniform("HandFireData", uniformBuffer);
            pass.draw(0, 6);
        }
    }

    private void ensureInitialized() {
        if (dataBuffer != null) return;
        dataBuffer = MemoryUtil.memAlloc(BUFFER_SIZE);
        ByteBuffer dummy = MemoryUtil.memAlloc(4).putInt(0);
        dummy.flip();
        dummyVertexBuffer = RenderSystem.getDevice().createBuffer(
            () -> "realclient:hand_fire_dummy_vertex", GpuBuffer.USAGE_VERTEX, dummy
        );
        MemoryUtil.memFree(dummy);
    }

    private GpuBuffer uploadUniform(CommandEncoder encoder) {
        GpuBuffer uniformBuffer = uniformBuffers.acquire();
        encoder.writeToBuffer(uniformBuffer.slice(), dataBuffer);
        return uniformBuffer;
    }

    public void close() {
        uniformBuffers.close();
        if (dummyVertexBuffer != null) { dummyVertexBuffer.close(); dummyVertexBuffer = null; }
        if (dataBuffer != null) { MemoryUtil.memFree(dataBuffer); dataBuffer = null; }
    }
}
