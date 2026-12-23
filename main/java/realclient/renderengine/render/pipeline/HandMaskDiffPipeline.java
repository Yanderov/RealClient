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

public final class HandMaskDiffPipeline {
    private static final BlendFunction REPLACE_BLEND = new BlendFunction(
        SourceFactor.ONE, DestFactor.ZERO, SourceFactor.ONE, DestFactor.ZERO
    );
    private static final RenderPipeline PIPELINE = RenderPipelines.register(
        RenderPipeline.builder(RenderPipelines.TRANSFORMS_AND_PROJECTION_SNIPPET)
            .withLocation(Identifier.of("realclient", "pipeline/hand_mask_diff"))
            .withVertexShader(Identifier.of("realclient", "core/hand_mask_diff"))
            .withFragmentShader(Identifier.of("realclient", "core/hand_mask_diff"))
            .withVertexFormat(VertexFormats.EMPTY, VertexFormat.DrawMode.TRIANGLES)
            .withUniform("MaskData", UniformType.UNIFORM_BUFFER)
            .withSampler("BeforeSampler")
            .withSampler("AfterSampler")
            .withSampler("DepthBeforeSampler")
            .withSampler("DepthAfterSampler")
            .withBlend(REPLACE_BLEND)
            .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
            .withDepthWrite(false)
            .withCull(false)
            .build()
    );
    private static final Vector4f COLOR_MODULATOR = new Vector4f(1, 1, 1, 1);
    private static final Vector3f MODEL_OFFSET = new Vector3f();
    private static final Matrix4f TEXTURE_MATRIX = new Matrix4f();
    private static final int BUFFER_SIZE = 16;

    private final UniformBufferRing uniformBuffers =
        new UniformBufferRing("realclient:hand_mask_diff_uniform", BUFFER_SIZE, 4);
    private GpuBuffer dummyVertexBuffer;
    private ByteBuffer dataBuffer;

    public void createMask(
        GpuTextureView target, GpuTextureView before, GpuTextureView after,
        GpuTextureView depthBefore, GpuTextureView depthAfter,
        int width, int height
    ) {
        if (target == null || before == null || after == null || depthBefore == null || depthAfter == null) return;
        ensureInitialized();

        dataBuffer.clear();
        dataBuffer.putFloat(width).putFloat(height).putFloat(0.0f).putFloat(0.0f);
        dataBuffer.flip();
        CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
        GpuBuffer uniformBuffer = uploadUniform(encoder);

        GpuBufferSlice transforms = RenderSystem.getDynamicUniforms().write(
            RenderSystem.getModelViewMatrix(), COLOR_MODULATOR, MODEL_OFFSET, TEXTURE_MATRIX
        );
        GpuSampler linear = RenderSystem.getSamplerCache().get(FilterMode.LINEAR);
        GpuSampler nearest = RenderSystem.getSamplerCache().get(FilterMode.NEAREST);

        try (RenderPass pass = encoder.createRenderPass(
            () -> "realclient:hand_mask_diff", target, OptionalInt.of(0x00000000)
        )) {
            pass.setPipeline(PIPELINE);
            pass.setVertexBuffer(0, dummyVertexBuffer);
            pass.bindTexture("BeforeSampler", before, linear);
            pass.bindTexture("AfterSampler", after, linear);
            pass.bindTexture("DepthBeforeSampler", depthBefore, nearest);
            pass.bindTexture("DepthAfterSampler", depthAfter, nearest);
            RenderSystem.bindDefaultUniforms(pass);
            pass.setUniform("DynamicTransforms", transforms);
            pass.setUniform("MaskData", uniformBuffer);
            pass.draw(0, 6);
        }
    }

    private void ensureInitialized() {
        if (dataBuffer != null) return;
        dataBuffer = MemoryUtil.memAlloc(BUFFER_SIZE);
        ByteBuffer dummy = MemoryUtil.memAlloc(4).putInt(0);
        dummy.flip();
        dummyVertexBuffer = RenderSystem.getDevice().createBuffer(
            () -> "realclient:hand_mask_diff_dummy_vertex", GpuBuffer.USAGE_VERTEX, dummy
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
