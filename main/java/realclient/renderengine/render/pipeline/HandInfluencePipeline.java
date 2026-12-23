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

public final class HandInfluencePipeline implements AutoCloseable {
    private static final int GRID_WIDTH = 128;
    private static final int MAX_REDUCE_CELL = 128;
    private static final int MAX_DILATION_CELLS = 32;
    private static final float MAX_EFFECT_REACH_PIXELS = 320.0f;
    private static final int BUFFER_SIZE = 32;
    private static final BlendFunction REPLACE_BLEND = new BlendFunction(
            SourceFactor.ONE, DestFactor.ZERO, SourceFactor.ONE, DestFactor.ZERO);
    private static final Vector4f COLOR_MODULATOR = new Vector4f(1, 1, 1, 1);
    private static final Vector3f MODEL_OFFSET = new Vector3f();
    private static final Matrix4f TEXTURE_MATRIX = new Matrix4f();

    private static final RenderPipeline REDUCE_PIPELINE = pipeline(
            "hand_influence_reduce", "hand_influence_reduce", true);
    private static final RenderPipeline DILATE_PIPELINE = pipeline(
            "hand_influence_dilate", "hand_influence_dilate", false);

    private final UniformBufferRing uniformBuffers =
            new UniformBufferRing("realclient:hand_influence_uniform", BUFFER_SIZE, 6);
    private GpuBuffer dummyVertexBuffer;
    private ByteBuffer dataBuffer;
    private GpuTexture reducedTexture;
    private GpuTexture horizontalTexture;
    private GpuTexture verticalTexture;
    private GpuTextureView reducedView;
    private GpuTextureView horizontalView;
    private GpuTextureView verticalView;
    private int gridWidth;
    private int gridHeight;

    public GpuTextureView build(GpuTextureView mask, GpuTextureView previousTrail,
                                int sourceWidth, int sourceHeight) {
        if (mask == null || previousTrail == null || sourceWidth <= 0 || sourceHeight <= 0) return null;
        ensureInitialized();
        int requestedWidth = Math.min(GRID_WIDTH, sourceWidth);
        int requestedHeight = Math.max(1, Math.min(sourceHeight,
                Math.round((float) sourceHeight * requestedWidth / sourceWidth)));
        ensureTextures(requestedWidth, requestedHeight);

        CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
        renderReduce(encoder, mask, previousTrail, sourceWidth, sourceHeight);

        int radiusX = Math.min(MAX_DILATION_CELLS,
                (int) Math.ceil(MAX_EFFECT_REACH_PIXELS * gridWidth / sourceWidth) + 1);
        int radiusY = Math.min(MAX_DILATION_CELLS,
                (int) Math.ceil(MAX_EFFECT_REACH_PIXELS * gridHeight / sourceHeight) + 1);
        renderDilate(encoder, reducedView, horizontalView, radiusX, 0, 1, 0,
                "realclient:hand_influence_horizontal");
        renderDilate(encoder, horizontalView, verticalView, 0, radiusY, 0, 1,
                "realclient:hand_influence_vertical");
        return verticalView;
    }

    private void renderReduce(CommandEncoder encoder, GpuTextureView mask, GpuTextureView previousTrail,
                              int sourceWidth, int sourceHeight) {
        GpuBuffer uniform = upload(encoder, sourceWidth, sourceHeight, gridWidth, gridHeight,
                MAX_REDUCE_CELL, 0, 0, 0);
        GpuSampler nearest = RenderSystem.getSamplerCache().get(FilterMode.NEAREST);
        try (RenderPass pass = encoder.createRenderPass(
                () -> "realclient:hand_influence_reduce", reducedView, OptionalInt.of(0))) {
            bindCommon(pass, REDUCE_PIPELINE, uniform);
            pass.bindTexture("MaskSampler", mask, nearest);
            pass.bindTexture("PreviousTrailSampler", previousTrail, nearest);
            pass.draw(0, 6);
        }
    }

    private void renderDilate(CommandEncoder encoder, GpuTextureView source, GpuTextureView target,
                              int radiusX, int radiusY, int directionX, int directionY, String name) {
        GpuBuffer uniform = upload(encoder, gridWidth, gridHeight, gridWidth, gridHeight,
                radiusX, radiusY, directionX, directionY);
        GpuSampler nearest = RenderSystem.getSamplerCache().get(FilterMode.NEAREST);
        try (RenderPass pass = encoder.createRenderPass(() -> name, target, OptionalInt.of(0))) {
            bindCommon(pass, DILATE_PIPELINE, uniform);
            pass.bindTexture("SourceSampler", source, nearest);
            pass.draw(0, 6);
        }
    }

    private void bindCommon(RenderPass pass, RenderPipeline pipeline, GpuBuffer uniform) {
        GpuBufferSlice transforms = RenderSystem.getDynamicUniforms().write(
                RenderSystem.getModelViewMatrix(), COLOR_MODULATOR, MODEL_OFFSET, TEXTURE_MATRIX);
        pass.setPipeline(pipeline);
        pass.setVertexBuffer(0, dummyVertexBuffer);
        RenderSystem.bindDefaultUniforms(pass);
        pass.setUniform("DynamicTransforms", transforms);
        pass.setUniform("HandInfluenceData", uniform);
    }

    private GpuBuffer upload(CommandEncoder encoder,
                             float sourceWidth, float sourceHeight, float outputWidth, float outputHeight,
                             float radiusX, float radiusY, float directionX, float directionY) {
        dataBuffer.clear();
        dataBuffer.putFloat(sourceWidth).putFloat(sourceHeight).putFloat(outputWidth).putFloat(outputHeight);
        dataBuffer.putFloat(radiusX).putFloat(radiusY).putFloat(directionX).putFloat(directionY);
        dataBuffer.flip();
        GpuBuffer buffer = uniformBuffers.acquire();
        encoder.writeToBuffer(buffer.slice(), dataBuffer);
        return buffer;
    }

    private static RenderPipeline pipeline(String location, String fragment, boolean reduce) {
        RenderPipeline.Builder builder = RenderPipeline.builder(RenderPipelines.TRANSFORMS_AND_PROJECTION_SNIPPET)
                .withLocation(Identifier.of("realclient", "pipeline/" + location))
                .withVertexShader(Identifier.of("realclient", "core/hand_influence"))
                .withFragmentShader(Identifier.of("realclient", "core/" + fragment))
                .withVertexFormat(VertexFormats.EMPTY, VertexFormat.DrawMode.TRIANGLES)
                .withUniform("HandInfluenceData", UniformType.UNIFORM_BUFFER)
                .withBlend(REPLACE_BLEND)
                .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
                .withDepthWrite(false)
                .withCull(false);
        if (reduce) {
            builder.withSampler("MaskSampler").withSampler("PreviousTrailSampler");
        } else {
            builder.withSampler("SourceSampler");
        }
        return RenderPipelines.register(builder.build());
    }

    private void ensureInitialized() {
        if (dataBuffer != null) return;
        dataBuffer = MemoryUtil.memAlloc(BUFFER_SIZE);
        ByteBuffer dummy = MemoryUtil.memAlloc(4).putInt(0);
        dummy.flip();
        dummyVertexBuffer = RenderSystem.getDevice().createBuffer(
                () -> "realclient:hand_influence_dummy_vertex", GpuBuffer.USAGE_VERTEX, dummy);
        MemoryUtil.memFree(dummy);
    }

    private void ensureTextures(int width, int height) {
        if (width == gridWidth && height == gridHeight && reducedTexture != null) return;
        closeTextures();
        gridWidth = width;
        gridHeight = height;
        reducedTexture = texture("hand_influence_reduced", width, height);
        horizontalTexture = texture("hand_influence_horizontal", width, height);
        verticalTexture = texture("hand_influence_vertical", width, height);
        reducedView = RenderSystem.getDevice().createTextureView(reducedTexture);
        horizontalView = RenderSystem.getDevice().createTextureView(horizontalTexture);
        verticalView = RenderSystem.getDevice().createTextureView(verticalTexture);
    }

    private static GpuTexture texture(String name, int width, int height) {
        return RenderSystem.getDevice().createTexture(
                () -> "realclient:" + name,
                GpuTexture.USAGE_TEXTURE_BINDING | GpuTexture.USAGE_RENDER_ATTACHMENT,
                TextureFormat.RGBA8, width, height, 1, 1);
    }

    private void closeTextures() {
        if (reducedView != null) { reducedView.close(); reducedView = null; }
        if (horizontalView != null) { horizontalView.close(); horizontalView = null; }
        if (verticalView != null) { verticalView.close(); verticalView = null; }
        if (reducedTexture != null) { reducedTexture.close(); reducedTexture = null; }
        if (horizontalTexture != null) { horizontalTexture.close(); horizontalTexture = null; }
        if (verticalTexture != null) { verticalTexture.close(); verticalTexture = null; }
        gridWidth = 0;
        gridHeight = 0;
    }

    @Override
    public void close() {
        closeTextures();
        uniformBuffers.close();
        if (dummyVertexBuffer != null) { dummyVertexBuffer.close(); dummyVertexBuffer = null; }
        if (dataBuffer != null) { MemoryUtil.memFree(dataBuffer); dataBuffer = null; }
    }
}
