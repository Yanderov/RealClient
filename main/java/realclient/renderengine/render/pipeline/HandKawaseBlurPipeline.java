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
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.textures.TextureFormat;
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

public final class HandKawaseBlurPipeline {
    private static final BlendFunction REPLACE_BLEND = new BlendFunction(
        SourceFactor.ONE, DestFactor.ZERO, SourceFactor.ONE, DestFactor.ZERO
    );
    private static final RenderPipeline DOWN_PIPELINE = createPipeline("hand_kawase_down");
    private static final RenderPipeline UP_PIPELINE = createPipeline("hand_kawase_up");
    private static final Vector4f COLOR_MODULATOR = new Vector4f(1, 1, 1, 1);
    private static final Vector3f MODEL_OFFSET = new Vector3f();
    private static final Matrix4f TEXTURE_MATRIX = new Matrix4f();
    private static final int MAX_ITERATIONS = 8;
    private static final int BUFFER_SIZE = 16;

    private final UniformBufferRing uniformBuffers =
        new UniformBufferRing("realclient:hand_kawase_uniform", BUFFER_SIZE, 24);
    private GpuBuffer dummyVertexBuffer;
    private ByteBuffer dataBuffer;
    private GpuTexture[] downTextures;
    private GpuTextureView[] downViews;
    private GpuTexture[] upTextures;
    private GpuTextureView[] upViews;
    private int[] downWidths;
    private int[] downHeights;
    private int[] upWidths;
    private int[] upHeights;
    private GpuTexture finalTexture;
    private GpuTextureView finalView;
    private int lastWidth;
    private int lastHeight;

    public GpuTextureView blur(
        GpuTexture sourceTexture, GpuTextureView sourceView,
        int width, int height, int iterations, float offset
    ) {
        if (sourceTexture == null || sourceView == null || width <= 0 || height <= 0) return null;
        ensureInitialized();
        ensureFramebuffers(width, height);
        iterations = Math.min(Math.max(iterations, 1), MAX_ITERATIONS);

        CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
        GpuTextureView currentSource = sourceView;
        int currentWidth = width;
        int currentHeight = height;

        for (int i = 0; i < iterations; i++) {
            renderPass(
                encoder, DOWN_PIPELINE, currentSource, downViews[i],
                currentWidth, currentHeight, offset, "realclient:hand_kawase_down_" + i
            );
            currentSource = downViews[i];
            currentWidth = downWidths[i];
            currentHeight = downHeights[i];
        }

        for (int i = iterations - 1; i >= 0; i--) {
            renderPass(
                encoder, UP_PIPELINE, currentSource, upViews[i],
                currentWidth, currentHeight, offset, "realclient:hand_kawase_up_" + i
            );
            currentSource = upViews[i];
            currentWidth = upWidths[i];
            currentHeight = upHeights[i];
        }

        renderPass(
            encoder, UP_PIPELINE, currentSource, finalView,
            currentWidth, currentHeight, offset, "realclient:hand_kawase_final"
        );
        return finalView;
    }

    private static RenderPipeline createPipeline(String name) {
        return RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.TRANSFORMS_AND_PROJECTION_SNIPPET)
                .withLocation(Identifier.of("realclient", "pipeline/" + name))
                .withVertexShader(Identifier.of("realclient", "core/" + name))
                .withFragmentShader(Identifier.of("realclient", "core/" + name))
                .withVertexFormat(VertexFormats.EMPTY, VertexFormat.DrawMode.TRIANGLES)
                .withUniform("KawaseData", UniformType.UNIFORM_BUFFER)
                .withSampler("Sampler0")
                .withBlend(REPLACE_BLEND)
                .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
                .withDepthWrite(false)
                .withCull(false)
                .build()
        );
    }

    private void ensureInitialized() {
        if (dataBuffer != null) return;
        dataBuffer = MemoryUtil.memAlloc(BUFFER_SIZE);
        ByteBuffer dummy = MemoryUtil.memAlloc(4).putInt(0);
        dummy.flip();
        dummyVertexBuffer = RenderSystem.getDevice().createBuffer(
            () -> "realclient:hand_kawase_dummy_vertex", GpuBuffer.USAGE_VERTEX, dummy
        );
        MemoryUtil.memFree(dummy);

        downTextures = new GpuTexture[MAX_ITERATIONS];
        downViews = new GpuTextureView[MAX_ITERATIONS];
        upTextures = new GpuTexture[MAX_ITERATIONS];
        upViews = new GpuTextureView[MAX_ITERATIONS];
        downWidths = new int[MAX_ITERATIONS];
        downHeights = new int[MAX_ITERATIONS];
        upWidths = new int[MAX_ITERATIONS];
        upHeights = new int[MAX_ITERATIONS];
    }

    private void ensureFramebuffers(int width, int height) {
        if (width == lastWidth && height == lastHeight && finalTexture != null) return;
        cleanupFramebuffers();

        finalTexture = createTexture("hand_kawase_final", width, height);
        finalView = RenderSystem.getDevice().createTextureView(finalTexture);

        int currentWidth = width;
        int currentHeight = height;
        for (int i = 0; i < MAX_ITERATIONS; i++) {
            currentWidth = Math.max(1, currentWidth / 2);
            currentHeight = Math.max(1, currentHeight / 2);
            downWidths[i] = currentWidth;
            downHeights[i] = currentHeight;
            upWidths[i] = currentWidth;
            upHeights[i] = currentHeight;
            downTextures[i] = createTexture("hand_kawase_down_" + i, currentWidth, currentHeight);
            downViews[i] = RenderSystem.getDevice().createTextureView(downTextures[i]);
            upTextures[i] = createTexture("hand_kawase_up_" + i, currentWidth, currentHeight);
            upViews[i] = RenderSystem.getDevice().createTextureView(upTextures[i]);
        }

        lastWidth = width;
        lastHeight = height;
    }

    private static GpuTexture createTexture(String name, int width, int height) {
        return RenderSystem.getDevice().createTexture(
            () -> "realclient:" + name,
            GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_COPY_SRC | GpuTexture.USAGE_TEXTURE_BINDING | GpuTexture.USAGE_RENDER_ATTACHMENT,
            TextureFormat.RGBA8, width, height, 1, 1
        );
    }

    private void renderPass(
        CommandEncoder encoder, RenderPipeline pipeline,
        GpuTextureView source, GpuTextureView target,
        int width, int height, float offset, String name
    ) {
        dataBuffer.clear();
        dataBuffer.putFloat(width).putFloat(height).putFloat(offset).putFloat(0.0f);
        dataBuffer.flip();
        GpuBuffer uniformBuffer = uploadUniform(encoder);

        GpuBufferSlice transforms = RenderSystem.getDynamicUniforms().write(
            RenderSystem.getModelViewMatrix(), COLOR_MODULATOR, MODEL_OFFSET, TEXTURE_MATRIX
        );
        GpuSampler sampler = RenderSystem.getSamplerCache().get(FilterMode.LINEAR);
        try (RenderPass pass = encoder.createRenderPass(() -> name, target, OptionalInt.of(0x00000000))) {
            pass.setPipeline(pipeline);
            pass.setVertexBuffer(0, dummyVertexBuffer);
            pass.bindTexture("Sampler0", source, sampler);
            RenderSystem.bindDefaultUniforms(pass);
            pass.setUniform("DynamicTransforms", transforms);
            pass.setUniform("KawaseData", uniformBuffer);
            pass.draw(0, 6);
        }
    }

    private GpuBuffer uploadUniform(CommandEncoder encoder) {
        GpuBuffer uniformBuffer = uniformBuffers.acquire();
        encoder.writeToBuffer(uniformBuffer.slice(), dataBuffer);
        return uniformBuffer;
    }

    private void cleanupFramebuffers() {
        if (finalView != null) { finalView.close(); finalView = null; }
        if (finalTexture != null) { finalTexture.close(); finalTexture = null; }
        if (downViews != null) {
            for (int i = 0; i < MAX_ITERATIONS; i++) {
                if (downViews[i] != null) { downViews[i].close(); downViews[i] = null; }
                if (downTextures[i] != null) { downTextures[i].close(); downTextures[i] = null; }
                if (upViews[i] != null) { upViews[i].close(); upViews[i] = null; }
                if (upTextures[i] != null) { upTextures[i].close(); upTextures[i] = null; }
            }
        }
        lastWidth = 0;
        lastHeight = 0;
    }

    public void close() {
        cleanupFramebuffers();
        uniformBuffers.close();
        if (dummyVertexBuffer != null) { dummyVertexBuffer.close(); dummyVertexBuffer = null; }
        if (dataBuffer != null) { MemoryUtil.memFree(dataBuffer); dataBuffer = null; }
        downTextures = null;
        downViews = null;
        upTextures = null;
        upViews = null;
        downWidths = null;
        downHeights = null;
        upWidths = null;
        upHeights = null;
    }
}
