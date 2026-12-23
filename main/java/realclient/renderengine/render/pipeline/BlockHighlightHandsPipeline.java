package realclient.renderengine.render.pipeline;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.nio.ByteBuffer;
import java.util.OptionalInt;
import net.minecraft.client.gl.GpuSampler;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gl.UniformType;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.util.Identifier;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.system.MemoryUtil;

public final class BlockHighlightHandsPipeline {
    private static final RenderPipeline PIPELINE = RenderPipelines.register(
        RenderPipeline.builder(RenderPipelines.TRANSFORMS_AND_PROJECTION_SNIPPET)
            .withLocation(Identifier.of("realclient", "pipeline/block_highlight_hands"))
            .withVertexShader(Identifier.of("realclient", "core/block_highlight_hands"))
            .withFragmentShader(Identifier.of("realclient", "core/block_highlight_hands"))
            .withVertexFormat(VertexFormats.EMPTY, VertexFormat.DrawMode.TRIANGLES)
            .withUniform("BlockHandsData", UniformType.UNIFORM_BUFFER)
            .withSampler("MaskSampler")
            .withBlend(BlendFunction.TRANSLUCENT)
            .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
            .withDepthWrite(false)
            .withCull(false)
            .build()
    );
    private static final Vector4f COLOR_MODULATOR = new Vector4f(1, 1, 1, 1);
    private static final Vector3f MODEL_OFFSET = new Vector3f();
    private static final Matrix4f TEXTURE_MATRIX = new Matrix4f();
    private static final int BUFFER_SIZE = 112;

    private final UniformBufferRing uniformBuffers =
            new UniformBufferRing("realclient:block_highlight_hands_uniform", BUFFER_SIZE, 4);
    private GpuBuffer dummyVertexBuffer;
    private ByteBuffer data;

    public void render(
        GpuTextureView target, GpuTextureView mask, int width, int height,
        String mode, float alpha, int[] themePalette,
        float speed, float scale, float brightness, float saturation,
        float contrast, float distortion, float detail, float themeStrength,
        float edgeSoftness, float edgeGlowStrength, float pulse, boolean useTheme
    ) {
        if (target == null || mask == null || width <= 0 || height <= 0 || alpha <= 0.0f) return;
        if (themePalette == null || themePalette.length == 0) return;
        ensureInitialized();

        data.clear();
        data.putFloat(width).putFloat(height)
            .putFloat((System.currentTimeMillis() % 10_000_000L) / 1000.0f)
            .putFloat(Math.min(1.0f, alpha));
        putColor(themePalette[0]);
        data.putFloat(modeIndex(mode));
        putColor(themePalette[Math.min(1, themePalette.length - 1)]);
        data.putFloat(Math.min(3, themePalette.length));
        putColor(themePalette[Math.min(2, themePalette.length - 1)]);
        data.putFloat(0.0f);
        data.putFloat(speed).putFloat(scale).putFloat(brightness).putFloat(saturation);
        data.putFloat(contrast).putFloat(distortion).putFloat(detail).putFloat(themeStrength);
        data.putFloat(edgeSoftness).putFloat(edgeGlowStrength).putFloat(pulse)
            .putFloat(useTheme ? 1.0f : 0.0f);
        data.flip();

        GpuBuffer uniformBuffer = uniformBuffers.acquire();
        CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
        encoder.writeToBuffer(uniformBuffer.slice(), data);
        GpuBufferSlice transforms = RenderSystem.getDynamicUniforms().write(
            RenderSystem.getModelViewMatrix(), COLOR_MODULATOR, MODEL_OFFSET, TEXTURE_MATRIX
        );
        GpuSampler sampler = RenderSystem.getSamplerCache().get(FilterMode.LINEAR);
        try (RenderPass pass = encoder.createRenderPass(
            () -> "realclient:block_highlight_hands", target, OptionalInt.empty()
        )) {
            pass.setPipeline(PIPELINE);
            pass.setVertexBuffer(0, dummyVertexBuffer);
            pass.bindTexture("MaskSampler", mask, sampler);
            RenderSystem.bindDefaultUniforms(pass);
            pass.setUniform("DynamicTransforms", transforms);
            pass.setUniform("BlockHandsData", uniformBuffer);
            pass.draw(0, 6);
        }
    }

    private static int modeIndex(String mode) {
        if ("Cloud".equalsIgnoreCase(mode)) return 1;
        if ("Rainbow".equalsIgnoreCase(mode)) return 2;
        if ("Water".equalsIgnoreCase(mode)) return 3;
        if ("Ocean".equalsIgnoreCase(mode)) return 4;
        return 0;
    }

    private void putColor(int color) {
        data.putFloat(((color >>> 16) & 0xFF) / 255.0f)
            .putFloat(((color >>> 8) & 0xFF) / 255.0f)
            .putFloat((color & 0xFF) / 255.0f);
    }

    private void ensureInitialized() {
        if (data != null) return;
        data = MemoryUtil.memAlloc(BUFFER_SIZE);
        ByteBuffer dummy = MemoryUtil.memAlloc(4).putInt(0);
        dummy.flip();
        dummyVertexBuffer = RenderSystem.getDevice().createBuffer(
            () -> "realclient:block_highlight_hands_dummy_vertex", GpuBuffer.USAGE_VERTEX, dummy
        );
        MemoryUtil.memFree(dummy);
    }

    public void close() {
        uniformBuffers.close();
        if (dummyVertexBuffer != null) { dummyVertexBuffer.close(); dummyVertexBuffer = null; }
        if (data != null) { MemoryUtil.memFree(data); data = null; }
    }
}
