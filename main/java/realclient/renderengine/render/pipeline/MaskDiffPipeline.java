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

public class MaskDiffPipeline {
    private static volatile int selectedHandSide;
    private static final Identifier PIPELINE_ID = Identifier.of("realclient", "pipeline/silentrot_hand_mask");
    private static final Identifier SMOOTH_PIPELINE_ID = Identifier.of("realclient", "pipeline/silentrot_hand_mask_smooth");
    private static final Identifier VERTEX_SHADER = Identifier.of("realclient", "core/mask_diff");
    private static final Identifier FRAGMENT_SHADER = Identifier.of("realclient", "core/silentrot_hand_mask");
    private static final Identifier SMOOTH_FRAGMENT_SHADER = Identifier.of("realclient", "core/silentrot_hand_mask_smooth");
    private static final BlendFunction REPLACE_BLEND = new BlendFunction(SourceFactor.ONE, DestFactor.ZERO, SourceFactor.ONE, DestFactor.ZERO);
    private static final RenderPipeline PIPELINE = RenderPipelines.register(
        RenderPipeline.builder(RenderPipelines.TRANSFORMS_AND_PROJECTION_SNIPPET)
            .withLocation(PIPELINE_ID)
            .withVertexShader(VERTEX_SHADER)
            .withFragmentShader(FRAGMENT_SHADER)
            .withVertexFormat(VertexFormats.EMPTY, VertexFormat.DrawMode.TRIANGLES)
            .withUniform("HandMaskUniforms", UniformType.UNIFORM_BUFFER)
            .withSampler("BeforeTexture")
            .withSampler("AfterTexture")
            .withSampler("BeforeDepth")
            .withSampler("AfterDepth")
            .withBlend(REPLACE_BLEND)
            .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
            .withDepthWrite(false)
            .withCull(false)
            .build()
    );
    private static final RenderPipeline SMOOTH_PIPELINE = RenderPipelines.register(
        RenderPipeline.builder(RenderPipelines.TRANSFORMS_AND_PROJECTION_SNIPPET)
            .withLocation(SMOOTH_PIPELINE_ID)
            .withVertexShader(VERTEX_SHADER)
            .withFragmentShader(SMOOTH_FRAGMENT_SHADER)
            .withVertexFormat(VertexFormats.EMPTY, VertexFormat.DrawMode.TRIANGLES)
            .withUniform("HandMaskUniforms", UniformType.UNIFORM_BUFFER)
            .withSampler("RawMask")
            .withBlend(REPLACE_BLEND)
            .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
            .withDepthWrite(false)
            .withCull(false)
            .build()
    );
    private static final Vector4f COLOR_MODULATOR = new Vector4f(1f, 1f, 1f, 1f);
    private static final Vector3f MODEL_OFFSET = new Vector3f(0, 0, 0);
    private static final Matrix4f TEXTURE_MATRIX = new Matrix4f();
    private static final int BUFFER_SIZE = 16;

    public static void setHandSelection(boolean bothHands, boolean mainHandLeft) {
        selectedHandSide = bothHands ? 0 : (mainHandLeft ? -1 : 1);
    }

    private final UniformBufferRing uniformBuffers =
        new UniformBufferRing("realclient:mask_diff_uniform", BUFFER_SIZE, 4);
    private GpuBuffer dummyVertexBuffer;
    private ByteBuffer dataBuffer;
    private GpuTexture rawMaskTexture;
    private GpuTextureView rawMaskView;
    private int rawMaskWidth;
    private int rawMaskHeight;
    private boolean initialized = false;

    private void ensureInitialized() {
        if (initialized) {
            return;
        }

        this.dataBuffer = MemoryUtil.memAlloc(BUFFER_SIZE);

        ByteBuffer dummyData = MemoryUtil.memAlloc(4);
        dummyData.putInt(0);
        dummyData.flip();
        this.dummyVertexBuffer = RenderSystem.getDevice().createBuffer(
            () -> "realclient:mask_diff_dummy_vertex",
            GpuBuffer.USAGE_VERTEX,
            dummyData
        );
        MemoryUtil.memFree(dummyData);
        initialized = true;
    }

    public void createMask(
        GpuTextureView targetView,
        GpuTextureView beforeView,
        GpuTextureView afterView,
        GpuTextureView depthBeforeView,
        GpuTextureView depthAfterView,
        int width,
        int height
    ) {
        ensureInitialized();

        CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
        ensureRawMask(width, height);
        GpuSampler sampler = RenderSystem.getSamplerCache().get(FilterMode.LINEAR);
        GpuSampler nearestSampler = RenderSystem.getSamplerCache().get(FilterMode.NEAREST);

        prepareUniformData(width, height);
        GpuBuffer rawUniformBuffer = uniformBuffers.acquire();
        encoder.writeToBuffer(rawUniformBuffer.slice(), dataBuffer);

        GpuBufferSlice dynamicTransforms = RenderSystem.getDynamicUniforms().write(
            RenderSystem.getModelViewMatrix(),
            COLOR_MODULATOR,
            MODEL_OFFSET,
            TEXTURE_MATRIX
        );

        try (RenderPass renderPass = encoder.createRenderPass(() -> "realclient:silentrot_hand_mask_raw", rawMaskView, OptionalInt.of(0x00000000))) {
            renderPass.setPipeline(PIPELINE);
            renderPass.setVertexBuffer(0, dummyVertexBuffer);
            renderPass.bindTexture("BeforeTexture", beforeView, sampler);
            renderPass.bindTexture("AfterTexture", afterView, sampler);
            renderPass.bindTexture("BeforeDepth", depthBeforeView, nearestSampler);
            renderPass.bindTexture("AfterDepth", depthAfterView, nearestSampler);
            RenderSystem.bindDefaultUniforms(renderPass);
            renderPass.setUniform("DynamicTransforms", dynamicTransforms);
            renderPass.setUniform("HandMaskUniforms", rawUniformBuffer);
            renderPass.draw(0, 6);
        }

        prepareUniformData(width, height);
        GpuBuffer smoothUniformBuffer = uniformBuffers.acquire();
        encoder.writeToBuffer(smoothUniformBuffer.slice(), dataBuffer);
        try (RenderPass renderPass = encoder.createRenderPass(() -> "realclient:silentrot_hand_mask_smooth", targetView, OptionalInt.of(0x00000000))) {
            renderPass.setPipeline(SMOOTH_PIPELINE);
            renderPass.setVertexBuffer(0, dummyVertexBuffer);
            renderPass.bindTexture("RawMask", rawMaskView, sampler);
            RenderSystem.bindDefaultUniforms(renderPass);
            renderPass.setUniform("DynamicTransforms", dynamicTransforms);
            renderPass.setUniform("HandMaskUniforms", smoothUniformBuffer);
            renderPass.draw(0, 6);
        }
    }

    private void prepareUniformData(int width, int height) {
        dataBuffer.clear();
        boolean left = selectedHandSide <= 0;
        boolean right = selectedHandSide >= 0;
        dataBuffer.putFloat(1.0F / Math.max(1, width));
        dataBuffer.putFloat(1.0F / Math.max(1, height));
        dataBuffer.putFloat(left ? 1.0F : 0.0F);
        dataBuffer.putFloat(right ? 1.0F : 0.0F);
        dataBuffer.flip();
    }

    private void ensureRawMask(int width, int height) {
        if (rawMaskTexture != null && rawMaskWidth == width && rawMaskHeight == height) return;
        closeRawMask();
        rawMaskTexture = RenderSystem.getDevice().createTexture(
                () -> "realclient:silentrot_hand_mask_raw",
                GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_COPY_SRC | GpuTexture.USAGE_TEXTURE_BINDING | GpuTexture.USAGE_RENDER_ATTACHMENT,
                TextureFormat.RGBA8, width, height, 1, 1);
        rawMaskView = RenderSystem.getDevice().createTextureView(rawMaskTexture);
        rawMaskWidth = width;
        rawMaskHeight = height;
    }

    private void closeRawMask() {
        if (rawMaskView != null) rawMaskView.close();
        if (rawMaskTexture != null) rawMaskTexture.close();
        rawMaskView = null;
        rawMaskTexture = null;
        rawMaskWidth = rawMaskHeight = 0;
    }

    public void close() {
        uniformBuffers.close();
        closeRawMask();
        if (dummyVertexBuffer != null) {
            dummyVertexBuffer.close();
            dummyVertexBuffer = null;
        }
        if (dataBuffer != null) {
            MemoryUtil.memFree(dataBuffer);
            dataBuffer = null;
        }
        initialized = false;
    }
}
