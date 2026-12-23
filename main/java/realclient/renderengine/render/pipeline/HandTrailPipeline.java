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

public final class HandTrailPipeline {
    private static final BlendFunction REPLACE_BLEND = new BlendFunction(
        SourceFactor.ONE, DestFactor.ZERO, SourceFactor.ONE, DestFactor.ZERO
    );
    private static final RenderPipeline PIPELINE = RenderPipelines.register(
        RenderPipeline.builder(RenderPipelines.TRANSFORMS_AND_PROJECTION_SNIPPET)
            .withLocation(Identifier.of("realclient", "pipeline/hand_trail"))
            .withVertexShader(Identifier.of("realclient", "core/hand_trail"))
            .withFragmentShader(Identifier.of("realclient", "core/hand_trail"))
            .withVertexFormat(VertexFormats.EMPTY, VertexFormat.DrawMode.TRIANGLES)
            .withUniform("HandTrailData", UniformType.UNIFORM_BUFFER)
            .withSampler("PrevTrailSampler")
            .withSampler("SceneSampler")
            .withSampler("MaskSampler")
            .withSampler("InfluenceSampler")
            .withBlend(REPLACE_BLEND)
            .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
            .withDepthWrite(false)
            .withCull(false)
            .build()
    );
    private static final Vector4f COLOR_MODULATOR = new Vector4f(1, 1, 1, 1);
    private static final Vector3f MODEL_OFFSET = new Vector3f();
    private static final Matrix4f TEXTURE_MATRIX = new Matrix4f();
    private static final int BUFFER_SIZE = 80;

    private final UniformBufferRing uniformBuffers =
        new UniformBufferRing("realclient:hand_trail_uniform", BUFFER_SIZE, 4);
    private GpuBuffer dummyVertexBuffer;
    private ByteBuffer dataBuffer;
    private GpuTexture[] textures;
    private GpuTextureView[] views;
    private int readIndex;
    private int width;
    private int height;

    public GpuTextureView update(
        GpuTextureView scene, GpuTextureView mask, GpuTextureView influence, int width, int height,
        float time, float intensity, float red, float green, float blue, float alpha,
        float radius, float speed, float flameHeight, float softness, float blurRadius,
        float smoke, float activity, float slash, float slashDirection, float trailFade
    ) {
        if (scene == null || mask == null || influence == null || width <= 0 || height <= 0) return null;
        ensureInitialized();
        ensureFramebuffers(width, height);

        int writeIndex = 1 - readIndex;
        prepareUniformData(
            width, height, time, intensity, red, green, blue, alpha,
            radius, speed, flameHeight, softness, blurRadius, smoke,
            activity, slash, slashDirection, trailFade
        );

        CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
        GpuBuffer uniformBuffer = uploadUniform(encoder);
        GpuBufferSlice transforms = RenderSystem.getDynamicUniforms().write(
            RenderSystem.getModelViewMatrix(), COLOR_MODULATOR, MODEL_OFFSET, TEXTURE_MATRIX
        );
        GpuSampler sampler = RenderSystem.getSamplerCache().get(FilterMode.LINEAR);
        GpuSampler influenceSampler = RenderSystem.getSamplerCache().get(FilterMode.NEAREST);

        try (RenderPass pass = encoder.createRenderPass(
            () -> "realclient:hand_trail", views[writeIndex], OptionalInt.of(0x00000000)
        )) {
            pass.setPipeline(PIPELINE);
            pass.setVertexBuffer(0, dummyVertexBuffer);
            pass.bindTexture("PrevTrailSampler", views[readIndex], sampler);
            pass.bindTexture("SceneSampler", scene, sampler);
            pass.bindTexture("MaskSampler", mask, sampler);

            pass.bindTexture("InfluenceSampler", influence, influenceSampler);
            RenderSystem.bindDefaultUniforms(pass);
            pass.setUniform("DynamicTransforms", transforms);
            pass.setUniform("HandTrailData", uniformBuffer);
            pass.draw(0, 6);
        }

        readIndex = writeIndex;
        return views[readIndex];
    }

    private void ensureInitialized() {
        if (dataBuffer != null) return;
        dataBuffer = MemoryUtil.memAlloc(BUFFER_SIZE);
        ByteBuffer dummy = MemoryUtil.memAlloc(4).putInt(0);
        dummy.flip();
        dummyVertexBuffer = RenderSystem.getDevice().createBuffer(
            () -> "realclient:hand_trail_dummy_vertex", GpuBuffer.USAGE_VERTEX, dummy
        );
        MemoryUtil.memFree(dummy);
        textures = new GpuTexture[2];
        views = new GpuTextureView[2];
    }

    private void ensureFramebuffers(int newWidth, int newHeight) {
        if (width == newWidth && height == newHeight && textures[0] != null && textures[1] != null) return;
        cleanupFramebuffers();

        for (int i = 0; i < 2; i++) {
            final int index = i;
            textures[i] = RenderSystem.getDevice().createTexture(
                () -> "realclient:hand_trail_" + index,
                GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_COPY_SRC | GpuTexture.USAGE_TEXTURE_BINDING | GpuTexture.USAGE_RENDER_ATTACHMENT,
                TextureFormat.RGBA8, newWidth, newHeight, 1, 1
            );
            views[i] = RenderSystem.getDevice().createTextureView(textures[i]);
        }
        width = newWidth;
        height = newHeight;
        readIndex = 0;
        clear();
    }

    public void clear() {
        if (views == null || views[0] == null || views[1] == null) return;
        CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
        for (int i = 0; i < 2; i++) {
            final int index = i;
            try (RenderPass ignored = encoder.createRenderPass(
                () -> "realclient:hand_trail_clear_" + index, views[i], OptionalInt.of(0x00000000)
            )) {

            }
        }
    }

    private void prepareUniformData(
        int width, int height, float time, float intensity,
        float red, float green, float blue, float alpha,
        float radius, float speed, float flameHeight, float softness,
        float blurRadius, float smoke, float activity,
        float slash, float slashDirection, float trailFade
    ) {
        dataBuffer.clear();
        dataBuffer.putFloat(width).putFloat(height).putFloat(time).putFloat(intensity);
        dataBuffer.putFloat(red).putFloat(green).putFloat(blue).putFloat(alpha);
        dataBuffer.putFloat(radius).putFloat(speed).putFloat(flameHeight).putFloat(softness);
        dataBuffer.putFloat(blurRadius).putFloat(smoke).putFloat(activity).putFloat(trailFade);
        dataBuffer.putFloat(slash).putFloat(slashDirection).putFloat(0.0f).putFloat(0.0f);
        dataBuffer.flip();
    }

    private GpuBuffer uploadUniform(CommandEncoder encoder) {
        GpuBuffer uniformBuffer = uniformBuffers.acquire();
        encoder.writeToBuffer(uniformBuffer.slice(), dataBuffer);
        return uniformBuffer;
    }

    private void cleanupFramebuffers() {
        if (views != null) {
            for (int i = 0; i < views.length; i++) {
                if (views[i] != null) { views[i].close(); views[i] = null; }
                if (textures[i] != null) { textures[i].close(); textures[i] = null; }
            }
        }
        width = 0;
        height = 0;
    }

    public GpuTexture texture() {
        return textures == null ? null : textures[readIndex];
    }

    public GpuTextureView currentView(int width, int height) {
        ensureInitialized();
        ensureFramebuffers(width, height);
        return views == null ? null : views[readIndex];
    }

    public void close() {
        cleanupFramebuffers();
        uniformBuffers.close();
        if (dummyVertexBuffer != null) { dummyVertexBuffer.close(); dummyVertexBuffer = null; }
        if (dataBuffer != null) { MemoryUtil.memFree(dataBuffer); dataBuffer = null; }
        textures = null;
        views = null;
    }
}
