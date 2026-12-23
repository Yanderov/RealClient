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

public final class HandsOverlayPipeline {
    private static final RenderPipeline PIPELINE = RenderPipelines.register(
        RenderPipeline.builder(RenderPipelines.TRANSFORMS_AND_PROJECTION_SNIPPET)
            .withLocation(Identifier.of("realclient", "pipeline/hands_overlay"))
            .withVertexShader(Identifier.of("realclient", "core/hands_overlay"))
            .withFragmentShader(Identifier.of("realclient", "core/hands_overlay"))
            .withVertexFormat(VertexFormats.EMPTY, VertexFormat.DrawMode.TRIANGLES)
            .withUniform("HandsOverlayData", UniformType.UNIFORM_BUFFER)
            .withSampler("MaskSampler")
            .withSampler("BlurSampler")
            .withBlend(BlendFunction.TRANSLUCENT)
            .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
            .withDepthWrite(false)
            .withCull(false)
            .build()
    );
    private static final RenderPipeline SILENT_PIPELINE = RenderPipelines.register(
        RenderPipeline.builder(RenderPipelines.TRANSFORMS_AND_PROJECTION_SNIPPET)
            .withLocation(Identifier.of("realclient", "pipeline/silentrot_hand_effects"))
            .withVertexShader(Identifier.of("realclient", "core/hands_overlay"))
            .withFragmentShader(Identifier.of("realclient", "core/silentrot_hand_effects"))
            .withVertexFormat(VertexFormats.EMPTY, VertexFormat.DrawMode.TRIANGLES)
            .withUniform("HandsOverlayData", UniformType.UNIFORM_BUFFER)
            .withSampler("MaskSampler")
            .withSampler("BlurSampler")
            .withBlend(BlendFunction.TRANSLUCENT)
            .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
            .withDepthWrite(false)
            .withCull(false)
            .build()
    );
    private static final Vector4f COLOR_MODULATOR = new Vector4f(1, 1, 1, 1);
    private static final Vector3f MODEL_OFFSET = new Vector3f();
    private static final Matrix4f TEXTURE_MATRIX = new Matrix4f();
    private static final int BUFFER_SIZE = 96;

    private final UniformBufferRing uniformBuffers =
            new UniformBufferRing("realclient:hands_overlay_uniform", BUFFER_SIZE, 8);
    private GpuBuffer dummyVertexBuffer;
    private ByteBuffer data;

    public void render(GpuTextureView target, GpuTextureView mask, GpuTextureView blur,
                       int width, int height, int[] palette, int mode, float opacity, float outlineWidth,
                       boolean outlineEnabled, boolean glowEnabled, boolean animated, float animationSpeed) {
        ensureInitialized();
        if (palette == null || palette.length == 0) return;
        data.clear();
        data.putFloat(width).putFloat(height).putFloat(opacity).putFloat(outlineWidth);
        putColor(palette[0], Math.min(3, palette.length));
        putColor(palette[Math.min(1, palette.length - 1)], 0.0f);
        putColor(palette[Math.min(2, palette.length - 1)], 0.0f);
        data.putFloat((System.currentTimeMillis() % 100000L) / 1000.0f);
        data.putFloat(animationSpeed).putFloat(0.0f).putFloat(0.0f);
        data.putFloat(mode).putFloat(outlineEnabled ? 1.0f : 0.0f)
            .putFloat(glowEnabled ? 1.0f : 0.0f).putFloat(animated ? 1.0f : 0.0f);
        data.flip();

        GpuBuffer uniformBuffer = uniformBuffers.acquire();
        CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
        encoder.writeToBuffer(uniformBuffer.slice(), data);
        GpuBufferSlice transforms = RenderSystem.getDynamicUniforms().write(
            RenderSystem.getModelViewMatrix(), COLOR_MODULATOR, MODEL_OFFSET, TEXTURE_MATRIX);
        GpuSampler sampler = RenderSystem.getSamplerCache().get(FilterMode.LINEAR);
        try (RenderPass pass = encoder.createRenderPass(() -> "realclient:hands_overlay", target, OptionalInt.empty())) {
            pass.setPipeline(PIPELINE);
            pass.setVertexBuffer(0, dummyVertexBuffer);
            pass.bindTexture("MaskSampler", mask, sampler);
            pass.bindTexture("BlurSampler", blur, sampler);
            RenderSystem.bindDefaultUniforms(pass);
            pass.setUniform("DynamicTransforms", transforms);
            pass.setUniform("HandsOverlayData", uniformBuffer);
            pass.draw(0, 6);
        }
    }

    public void renderSilent(GpuTextureView target, GpuTextureView mask, GpuTextureView blur,
                             int width, int height, int color, int effect,
                             float opacity, float thickness, float strength, float time, float tapScale) {
        ensureInitialized();
        if (target == null || mask == null || blur == null) return;

        data.clear();
        data.putFloat(width).putFloat(height).putFloat(opacity).putFloat(thickness);
        putColor(color, effect == 4 ? strength : 1.0f);
        putColor(0, 0.0f);
        putColor(0, 0.0f);
        data.putFloat(time).putFloat(0.0f).putFloat(tapScale).putFloat(0.0f);
        data.putFloat(effect).putFloat(0.0f).putFloat(0.0f).putFloat(0.0f);
        data.flip();

        GpuBuffer uniformBuffer = uniformBuffers.acquire();
        CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
        encoder.writeToBuffer(uniformBuffer.slice(), data);
        GpuBufferSlice transforms = RenderSystem.getDynamicUniforms().write(
            RenderSystem.getModelViewMatrix(), COLOR_MODULATOR, MODEL_OFFSET, TEXTURE_MATRIX);
        GpuSampler sampler = RenderSystem.getSamplerCache().get(FilterMode.LINEAR);
        try (RenderPass pass = encoder.createRenderPass(() -> "realclient:silentrot_hand_effect", target, OptionalInt.empty())) {
            pass.setPipeline(SILENT_PIPELINE);
            pass.setVertexBuffer(0, dummyVertexBuffer);
            pass.bindTexture("MaskSampler", mask, sampler);
            pass.bindTexture("BlurSampler", blur, sampler);
            RenderSystem.bindDefaultUniforms(pass);
            pass.setUniform("DynamicTransforms", transforms);
            pass.setUniform("HandsOverlayData", uniformBuffer);
            pass.draw(0, 6);
        }
    }

    private void putColor(int color, float fourth) {
        data.putFloat(((color >> 16) & 255) / 255.0f);
        data.putFloat(((color >> 8) & 255) / 255.0f);
        data.putFloat((color & 255) / 255.0f).putFloat(fourth);
    }

    private void ensureInitialized() {
        if (data != null) return;
        data = MemoryUtil.memAlloc(BUFFER_SIZE);
        ByteBuffer dummy = MemoryUtil.memAlloc(4).putInt(0);
        dummy.flip();
        dummyVertexBuffer = RenderSystem.getDevice().createBuffer(
            () -> "realclient:hands_overlay_dummy_vertex", GpuBuffer.USAGE_VERTEX, dummy);
        MemoryUtil.memFree(dummy);
    }

    public void close() {
        uniformBuffers.close();
        if (dummyVertexBuffer != null) { dummyVertexBuffer.close(); dummyVertexBuffer = null; }
        if (data != null) { MemoryUtil.memFree(data); data = null; }
    }
}
