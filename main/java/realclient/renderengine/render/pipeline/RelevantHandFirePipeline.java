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

public final class RelevantHandFirePipeline {
    private static final BlendFunction REPLACE = new BlendFunction(
        SourceFactor.ONE, DestFactor.ZERO, SourceFactor.ONE, DestFactor.ZERO
    );
    private static final BlendFunction RELEVANT_ADDITIVE = new BlendFunction(
        SourceFactor.SRC_ALPHA, DestFactor.ONE, SourceFactor.ONE, DestFactor.ONE
    );

    private static final Identifier VERTEX = Identifier.of("realclient", "core/relevant_hand_fire");
    private static final RenderPipeline MASK = pipeline(
        "relevant_hand_fire_mask", "relevant_hand_fire_mask", "MaskData", REPLACE,
        "DepthBeforeSampler", "DepthAfterSampler"
    );
    private static final RenderPipeline CURRENT = pipeline(
        "relevant_hand_fire_current", "relevant_hand_fire_current", "CurrentData", REPLACE,
        "MaskSampler", "SceneSampler"
    );
    private static final RenderPipeline ACCUM = pipeline(
        "relevant_hand_fire_accum", "relevant_hand_fire_accum", "AccumData", REPLACE,
        "PreviousSampler", "CurrentSampler"
    );
    private static final RenderPipeline GAUSS_H = pipeline(
        "relevant_hand_fire_gaussian_h", "relevant_hand_fire_gaussian", "GaussianData", REPLACE,
        "SourceSampler"
    );
    private static final RenderPipeline GAUSS_V = pipeline(
        "relevant_hand_fire_gaussian_v", "relevant_hand_fire_gaussian", "GaussianData", REPLACE,
        "SourceSampler"
    );
    private static final RenderPipeline COMPOSITE_ADDITIVE = pipeline(
        "relevant_hand_fire_composite_add", "relevant_hand_fire_composite", "CompositeData", RELEVANT_ADDITIVE,
        "TrailSampler", "BlurSampler", "MaskSampler"
    );
    private static final RenderPipeline COMPOSITE_ALPHA = pipeline(
        "relevant_hand_fire_composite_alpha", "relevant_hand_fire_composite", "CompositeData", BlendFunction.TRANSLUCENT,
        "TrailSampler", "BlurSampler", "MaskSampler"
    );

    private static final Vector4f COLOR_MODULATOR = new Vector4f(1, 1, 1, 1);
    private static final Vector3f MODEL_OFFSET = new Vector3f();
    private static final Matrix4f TEXTURE_MATRIX = new Matrix4f();

    private GpuBuffer dummyVertexBuffer;
    private final UniformBufferRing maskUbos =
        new UniformBufferRing("realclient:relevant_hand_fire_mask_ubo", 16, 4);
    private final UniformBufferRing currentUbos =
        new UniformBufferRing("realclient:relevant_hand_fire_current_ubo", 64, 4);
    private final UniformBufferRing accumUbos =
        new UniformBufferRing("realclient:relevant_hand_fire_accum_ubo", 32, 4);
    private final UniformBufferRing gaussianUbos =
        new UniformBufferRing("realclient:relevant_hand_fire_gaussian_ubo", 48, 8);
    private final UniformBufferRing compositeUbos =
        new UniformBufferRing("realclient:relevant_hand_fire_composite_ubo", 80, 4);
    private ByteBuffer scratch;

    private GpuTexture currentTexture;
    private GpuTextureView currentView;
    private final GpuTexture[] accumTextures = new GpuTexture[2];
    private final GpuTextureView[] accumViews = new GpuTextureView[2];
    private GpuTexture blurTextureA;
    private GpuTexture blurTextureB;
    private GpuTextureView blurViewA;
    private GpuTextureView blurViewB;
    private int readAccum;
    private int width;
    private int height;

    private static RenderPipeline pipeline(
        String name, String fragment, String uniform, BlendFunction blend, String... samplers
    ) {
        RenderPipeline.Builder builder = RenderPipeline.builder(RenderPipelines.TRANSFORMS_AND_PROJECTION_SNIPPET)
            .withLocation(Identifier.of("realclient", "pipeline/" + name))
            .withVertexShader(VERTEX)
            .withFragmentShader(Identifier.of("realclient", "core/" + fragment))
            .withVertexFormat(VertexFormats.EMPTY, VertexFormat.DrawMode.TRIANGLES)
            .withUniform(uniform, UniformType.UNIFORM_BUFFER)
            .withBlend(blend)
            .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
            .withDepthWrite(false)
            .withCull(false);
        for (String sampler : samplers) builder.withSampler(sampler);
        return RenderPipelines.register(builder.build());
    }

    public void createMask(
        GpuTextureView target, GpuTextureView depthBefore, GpuTextureView depthAfter,
        int width, int height
    ) {
        if (target == null || depthBefore == null || depthAfter == null || width <= 0 || height <= 0) return;
        ensureInitialized();
        scratch.clear();
        scratch.putFloat(width).putFloat(height).putFloat(0.0f).putFloat(0.0f);
        scratch.flip();
        CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
        GpuBuffer maskUbo = upload(encoder, maskUbos);
        GpuSampler nearest = RenderSystem.getSamplerCache().get(FilterMode.NEAREST);
        try (RenderPass pass = renderPass(encoder, "mask", target, true)) {
            setup(pass, MASK, maskUbo, "MaskData");
            pass.bindTexture("DepthBeforeSampler", depthBefore, nearest);
            pass.bindTexture("DepthAfterSampler", depthAfter, nearest);
            pass.draw(0, 6);
        }
    }

    public GpuTextureView update(
        GpuTextureView mask, GpuTextureView scene, int width, int height,
        float time, float themeR, float themeG, float themeB,
        float brightness, float opacity, float distortion, float lift, float waves,
        float themeStrength, boolean tintFromItem, float persistence, float fireHeight
    ) {
        if (mask == null || scene == null || width <= 0 || height <= 0) return null;
        ensureInitialized();
        ensureTextures(width, height);

        scratch.clear();
        scratch.putFloat(width).putFloat(height).putFloat(time).putFloat(brightness);
        scratch.putFloat(themeR).putFloat(themeG).putFloat(themeB).putFloat(opacity);
        scratch.putFloat(distortion).putFloat(lift).putFloat(waves).putFloat(themeStrength);
        scratch.putFloat(0.0f).putFloat(tintFromItem ? 1.0f : 0.0f).putFloat(0.0f).putFloat(0.0f);
        scratch.flip();
        CommandEncoder currentEncoder = RenderSystem.getDevice().createCommandEncoder();
        GpuBuffer currentUbo = upload(currentEncoder, currentUbos);
        GpuSampler linear = RenderSystem.getSamplerCache().get(FilterMode.LINEAR);
        try (RenderPass pass = renderPass(currentEncoder, "current", currentView, true)) {
            setup(pass, CURRENT, currentUbo, "CurrentData");
            pass.bindTexture("MaskSampler", mask, linear);
            pass.bindTexture("SceneSampler", scene, linear);
            pass.draw(0, 6);
        }

        int writeAccum = 1 - readAccum;
        scratch.clear();
        scratch.putFloat(persistence).putFloat(time).putFloat(lift).putFloat(waves);
        scratch.putFloat(distortion).putFloat(fireHeight).putFloat(0.0f).putFloat(0.0f);
        scratch.flip();
        CommandEncoder accumEncoder = RenderSystem.getDevice().createCommandEncoder();
        GpuBuffer accumUbo = upload(accumEncoder, accumUbos);
        try (RenderPass pass = renderPass(accumEncoder, "accum", accumViews[writeAccum], true)) {
            setup(pass, ACCUM, accumUbo, "AccumData");
            pass.bindTexture("PreviousSampler", accumViews[readAccum], linear);
            pass.bindTexture("CurrentSampler", currentView, linear);
            pass.draw(0, 6);
        }
        readAccum = writeAccum;
        return accumViews[readAccum];
    }

    public GpuTextureView blur(GpuTextureView source, int width, int height, float radius) {
        if (source == null || width <= 0 || height <= 0) return source;
        ensureInitialized();
        ensureTextures(width, height);

        float sigma = Math.max(0.5f, radius);
        int support = Math.max(1, Math.min(64, (int) Math.ceil(sigma * 2.0f)));
        float gaussianX = 1.0f / (2.50662f * sigma);
        float gaussianY = (float) Math.exp(-0.5f / (sigma * sigma));
        float gaussianZ = gaussianY * gaussianY;

        gaussianPass(GAUSS_H, "gaussian_h", source, blurViewA, width, height,
            1.0f, 0.0f, gaussianX, gaussianY, gaussianZ, support);
        gaussianPass(GAUSS_V, "gaussian_v", blurViewA, blurViewB, width, height,
            0.0f, 1.0f, gaussianX, gaussianY, gaussianZ, support);
        return blurViewB;
    }

    public void composite(
        GpuTextureView target, GpuTextureView trail, GpuTextureView blurred, GpuTextureView mask,
        float time, float themeR, float themeG, float themeB,
        float opacity, float brightness, float lift, float waves, float distortion,
        boolean smearHand, boolean tintFromItem, float fireHeight, float sharpness,
        float smearStrength, float innerFill, float themeStrength, boolean additive
    ) {
        if (target == null || trail == null || blurred == null || mask == null) return;
        ensureInitialized();
        scratch.clear();
        scratch.putFloat(opacity).putFloat(brightness).putFloat(time).putFloat(lift);
        scratch.putFloat(themeR).putFloat(themeG).putFloat(themeB).putFloat(waves);
        scratch.putFloat(distortion).putFloat(smearHand ? 1.0f : 0.0f)
            .putFloat(0.0f).putFloat(tintFromItem ? 1.0f : 0.0f);
        scratch.putFloat(fireHeight).putFloat(sharpness).putFloat(smearStrength).putFloat(innerFill);
        scratch.putFloat(themeStrength).putFloat(0.0f).putFloat(0.0f).putFloat(0.0f);
        scratch.flip();
        CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
        GpuBuffer compositeUbo = upload(encoder, compositeUbos);
        GpuSampler linear = RenderSystem.getSamplerCache().get(FilterMode.LINEAR);
        try (RenderPass pass = renderPass(encoder, "composite", target, false)) {
            setup(pass, additive ? COMPOSITE_ADDITIVE : COMPOSITE_ALPHA, compositeUbo, "CompositeData");
            pass.bindTexture("TrailSampler", trail, linear);
            pass.bindTexture("BlurSampler", blurred, linear);
            pass.bindTexture("MaskSampler", mask, linear);
            pass.draw(0, 6);
        }
    }

    public void clearHistory() {
        if (accumViews[0] == null || accumViews[1] == null) return;
        CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
        for (int i = 0; i < 2; i++) {
            final int index = i;
            try (RenderPass ignored = encoder.createRenderPass(
                () -> "realclient:relevant_hand_fire_clear_" + index,
                accumViews[i], OptionalInt.of(0x00000000)
            )) {

            }
        }
        readAccum = 0;
    }

    private void gaussianPass(
        RenderPipeline pipeline, String name, GpuTextureView source, GpuTextureView target,
        int width, int height, float dirX, float dirY,
        float gaussianX, float gaussianY, float gaussianZ, int support
    ) {
        scratch.clear();
        scratch.putFloat(dirX).putFloat(dirY)
            .putFloat(1.0f / Math.max(1, width)).putFloat(1.0f / Math.max(1, height));
        scratch.putFloat(gaussianX).putFloat(gaussianY).putFloat(gaussianZ).putFloat(support);
        scratch.putFloat(1.0f).putFloat(0.0f).putFloat(0.0f).putFloat(0.0f);
        scratch.flip();
        CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
        GpuBuffer gaussianUbo = upload(encoder, gaussianUbos);
        GpuSampler linear = RenderSystem.getSamplerCache().get(FilterMode.LINEAR);
        try (RenderPass pass = renderPass(encoder, name, target, true)) {
            setup(pass, pipeline, gaussianUbo, "GaussianData");
            pass.bindTexture("SourceSampler", source, linear);
            pass.draw(0, 6);
        }
    }

    private void ensureInitialized() {
        if (scratch != null) return;
        scratch = MemoryUtil.memAlloc(80);
        ByteBuffer dummy = MemoryUtil.memAlloc(4).putInt(0);
        dummy.flip();
        dummyVertexBuffer = RenderSystem.getDevice().createBuffer(
            () -> "realclient:relevant_hand_fire_dummy_vertex", GpuBuffer.USAGE_VERTEX, dummy
        );
        MemoryUtil.memFree(dummy);
    }

    private void ensureTextures(int newWidth, int newHeight) {
        if (newWidth == width && newHeight == height && currentTexture != null) return;
        closeTextures();
        currentTexture = texture("current", newWidth, newHeight);
        currentView = RenderSystem.getDevice().createTextureView(currentTexture);
        for (int i = 0; i < 2; i++) {
            accumTextures[i] = texture("accum_" + i, newWidth, newHeight);
            accumViews[i] = RenderSystem.getDevice().createTextureView(accumTextures[i]);
        }
        blurTextureA = texture("blur_a", newWidth, newHeight);
        blurViewA = RenderSystem.getDevice().createTextureView(blurTextureA);
        blurTextureB = texture("blur_b", newWidth, newHeight);
        blurViewB = RenderSystem.getDevice().createTextureView(blurTextureB);
        width = newWidth;
        height = newHeight;
        clearHistory();
    }

    private static GpuTexture texture(String name, int width, int height) {
        return RenderSystem.getDevice().createTexture(
            () -> "realclient:relevant_hand_fire_" + name,
            GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_COPY_SRC | GpuTexture.USAGE_TEXTURE_BINDING | GpuTexture.USAGE_RENDER_ATTACHMENT,
            TextureFormat.RGBA8, width, height, 1, 1
        );
    }

    private RenderPass renderPass(CommandEncoder encoder, String name, GpuTextureView target, boolean clear) {
        return encoder.createRenderPass(
            () -> "realclient:relevant_hand_fire_" + name,
            target, clear ? OptionalInt.of(0x00000000) : OptionalInt.empty()
        );
    }

    private void setup(RenderPass pass, RenderPipeline pipeline, GpuBuffer ubo, String uniformName) {
        pass.setPipeline(pipeline);
        pass.setVertexBuffer(0, dummyVertexBuffer);
        RenderSystem.bindDefaultUniforms(pass);
        GpuBufferSlice transforms = RenderSystem.getDynamicUniforms().write(
            RenderSystem.getModelViewMatrix(), COLOR_MODULATOR, MODEL_OFFSET, TEXTURE_MATRIX
        );
        pass.setUniform("DynamicTransforms", transforms);
        pass.setUniform(uniformName, ubo);
    }

    private GpuBuffer upload(CommandEncoder encoder, UniformBufferRing buffers) {
        GpuBuffer target = buffers.acquire();
        encoder.writeToBuffer(target.slice(), scratch);
        return target;
    }

    private void closeTextures() {
        currentView = close(currentView);
        currentTexture = close(currentTexture);
        for (int i = 0; i < 2; i++) {
            accumViews[i] = close(accumViews[i]);
            accumTextures[i] = close(accumTextures[i]);
        }
        blurViewA = close(blurViewA);
        blurTextureA = close(blurTextureA);
        blurViewB = close(blurViewB);
        blurTextureB = close(blurTextureB);
        width = 0;
        height = 0;
        readAccum = 0;
    }

    public void close() {
        closeTextures();
        maskUbos.close();
        currentUbos.close();
        accumUbos.close();
        gaussianUbos.close();
        compositeUbos.close();
        dummyVertexBuffer = close(dummyVertexBuffer);
        if (scratch != null) {
            MemoryUtil.memFree(scratch);
            scratch = null;
        }
    }

    private static GpuBuffer close(GpuBuffer buffer) {
        if (buffer != null) buffer.close();
        return null;
    }

    private static GpuTexture close(GpuTexture texture) {
        if (texture != null) texture.close();
        return null;
    }

    private static GpuTextureView close(GpuTextureView view) {
        if (view != null) view.close();
        return null;
    }
}
