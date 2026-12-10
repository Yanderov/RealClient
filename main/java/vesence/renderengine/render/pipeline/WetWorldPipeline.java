package vesence.renderengine.render.pipeline;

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
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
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

/** Screen-space ground reflections used by Ambience's WetWorld effect. */
@Environment(EnvType.CLIENT)
public final class WetWorldPipeline implements AutoCloseable {
    private static final Identifier VERTEX_SHADER = Identifier.of("vesence", "core/atmospheric_fog");
    private static final BlendFunction REPLACE = new BlendFunction(
            SourceFactor.ONE, DestFactor.ZERO, SourceFactor.ONE, DestFactor.ZERO
    );
    private static final RenderPipeline REFLECTION_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.TRANSFORMS_AND_PROJECTION_SNIPPET)
                    .withLocation(Identifier.of("vesence", "pipeline/wet_world_reflections"))
                    .withVertexShader(VERTEX_SHADER)
                    .withFragmentShader(Identifier.of("vesence", "core/wet_world_reflections"))
                    .withVertexFormat(VertexFormats.EMPTY, VertexFormat.DrawMode.TRIANGLES)
                    .withUniform("WetWorldData", UniformType.UNIFORM_BUFFER)
                    .withSampler("SceneSampler")
                    .withSampler("DepthSampler")
                    .withBlend(REPLACE)
                    .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
                    .withDepthWrite(false).withCull(false).build()
    );
    private static final RenderPipeline COMPOSITE_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.TRANSFORMS_AND_PROJECTION_SNIPPET)
                    .withLocation(Identifier.of("vesence", "pipeline/wet_world_composite"))
                    .withVertexShader(VERTEX_SHADER)
                    .withFragmentShader(Identifier.of("vesence", "core/wet_world_composite"))
                    .withVertexFormat(VertexFormats.EMPTY, VertexFormat.DrawMode.TRIANGLES)
                    .withSampler("SceneSampler")
                    .withSampler("ReflectionSampler")
                    .withBlend(REPLACE)
                    .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
                    .withDepthWrite(false).withCull(false).build()
    );

    private static final int UBO_SIZE = 224;
    private static final Vector4f WHITE = new Vector4f(1, 1, 1, 1);
    private static final Vector3f ZERO = new Vector3f();
    private static final Matrix4f IDENTITY = new Matrix4f();

    private final Matrix4f inverseProjection = new Matrix4f();
    private final Matrix4f inverseView = new Matrix4f();
    private ByteBuffer scratch;
    private GpuBuffer uniformBuffer;
    private GpuBuffer dummyVertexBuffer;
    private GpuTexture sceneCopy;
    private GpuTexture depthCopy;
    private GpuTexture reflectionTexture;
    private GpuTextureView sceneView;
    private GpuTextureView depthView;
    private GpuTextureView reflectionView;
    private int width = -1;
    private int height = -1;
    private long animationOriginNanos;

    public void render(MinecraftClient client, Matrix4f projection, Matrix4f view,
                       float strength, float roughness, boolean wetSurface, float rain) {
        if (client == null || client.world == null || client.player == null || projection == null || view == null) return;
        Framebuffer framebuffer = client.getFramebuffer();
        if (framebuffer == null || framebuffer.getColorAttachment() == null
                || framebuffer.getDepthAttachment() == null) return;
        int frameWidth = framebuffer.textureWidth;
        int frameHeight = framebuffer.textureHeight;
        if (frameWidth <= 0 || frameHeight <= 0) return;

        ensureInitialized();
        ensureTextures(frameWidth, frameHeight);
        inverseProjection.set(projection).invert();
        inverseView.set(view).invert();
        long now = System.nanoTime();
        if (animationOriginNanos == 0L) animationOriginNanos = now;
        float time = (now - animationOriginNanos) * 1.0E-9F;

        CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
        encoder.copyTextureToTexture(framebuffer.getColorAttachment(), sceneCopy,
                0, 0, 0, 0, 0, frameWidth, frameHeight);
        encoder.copyTextureToTexture(framebuffer.getDepthAttachment(), depthCopy,
                0, 0, 0, 0, 0, frameWidth, frameHeight);
        // Minecraft 1.21.11 uses OpenGL [-1, 1] clip-space depth.
        writeUniform(encoder, projection, frameWidth, frameHeight, false,
                time, strength, roughness, wetSurface, rain);

        GpuBufferSlice transforms = RenderSystem.getDynamicUniforms().write(
                RenderSystem.getModelViewMatrix(), WHITE, ZERO, IDENTITY
        );
        GpuSampler linear = RenderSystem.getSamplerCache().get(FilterMode.LINEAR);
        GpuSampler nearest = RenderSystem.getSamplerCache().get(FilterMode.NEAREST);
        try (RenderPass pass = encoder.createRenderPass(
                () -> "vesence:wet_world_reflections", reflectionView, OptionalInt.of(0x00000000))) {
            pass.setPipeline(REFLECTION_PIPELINE);
            pass.setVertexBuffer(0, dummyVertexBuffer);
            pass.bindTexture("SceneSampler", sceneView, linear);
            pass.bindTexture("DepthSampler", depthView, nearest);
            RenderSystem.bindDefaultUniforms(pass);
            pass.setUniform("DynamicTransforms", transforms);
            pass.setUniform("WetWorldData", uniformBuffer);
            pass.draw(0, 6);
        }

        try (RenderPass pass = encoder.createRenderPass(
                () -> "vesence:wet_world_composite", framebuffer.getColorAttachmentView(), OptionalInt.empty())) {
            pass.setPipeline(COMPOSITE_PIPELINE);
            pass.setVertexBuffer(0, dummyVertexBuffer);
            pass.bindTexture("SceneSampler", sceneView, linear);
            pass.bindTexture("ReflectionSampler", reflectionView, linear);
            RenderSystem.bindDefaultUniforms(pass);
            pass.setUniform("DynamicTransforms", transforms);
            pass.draw(0, 6);
        }
    }

    private void ensureInitialized() {
        if (scratch != null) return;
        scratch = MemoryUtil.memAlloc(UBO_SIZE);
        ByteBuffer dummy = MemoryUtil.memAlloc(4);
        dummy.putInt(0).flip();
        dummyVertexBuffer = RenderSystem.getDevice().createBuffer(
                () -> "vesence:wet_world_dummy", GpuBuffer.USAGE_VERTEX, dummy);
        MemoryUtil.memFree(dummy);
        uniformBuffer = RenderSystem.getDevice().createBuffer(
                () -> "vesence:wet_world_ubo",
                GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, UBO_SIZE);
    }

    private void ensureTextures(int frameWidth, int frameHeight) {
        if (frameWidth == width && frameHeight == height && reflectionTexture != null) return;
        closeTextures();
        int sampled = GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING;
        sceneCopy = createTexture("scene", sampled, TextureFormat.RGBA8, frameWidth, frameHeight);
        depthCopy = createTexture("depth", sampled, TextureFormat.DEPTH32, frameWidth, frameHeight);
        int lowWidth = Math.max(1, frameWidth / 2);
        int lowHeight = Math.max(1, frameHeight / 2);
        reflectionTexture = createTexture("reflection",
                GpuTexture.USAGE_TEXTURE_BINDING | GpuTexture.USAGE_RENDER_ATTACHMENT,
                TextureFormat.RGBA8, lowWidth, lowHeight);
        sceneView = RenderSystem.getDevice().createTextureView(sceneCopy);
        depthView = RenderSystem.getDevice().createTextureView(depthCopy);
        reflectionView = RenderSystem.getDevice().createTextureView(reflectionTexture);
        width = frameWidth;
        height = frameHeight;
    }

    private GpuTexture createTexture(String name, int usage, TextureFormat format, int textureWidth, int textureHeight) {
        return RenderSystem.getDevice().createTexture(
                () -> "vesence:wet_world_" + name,
                usage, format, textureWidth, textureHeight, 1, 1);
    }

    private void writeUniform(CommandEncoder encoder, Matrix4f projection,
                              int frameWidth, int frameHeight, boolean zeroToOneDepth, float time,
                              float strength, float roughness, boolean wetSurface, float rain) {
        scratch.clear();
        putMatrix(inverseProjection);
        putMatrix(inverseView);
        putMatrix(projection);
        scratch.putFloat(frameWidth).putFloat(frameHeight).putFloat(zeroToOneDepth ? 1.0F : 0.0F).putFloat(time);
        scratch.putFloat(strength).putFloat(roughness).putFloat(wetSurface ? 1.0F : 0.0F).putFloat(rain);
        scratch.flip();
        encoder.writeToBuffer(uniformBuffer.slice(), scratch);
    }

    private void putMatrix(Matrix4f matrix) {
        scratch.putFloat(matrix.m00()).putFloat(matrix.m01()).putFloat(matrix.m02()).putFloat(matrix.m03());
        scratch.putFloat(matrix.m10()).putFloat(matrix.m11()).putFloat(matrix.m12()).putFloat(matrix.m13());
        scratch.putFloat(matrix.m20()).putFloat(matrix.m21()).putFloat(matrix.m22()).putFloat(matrix.m23());
        scratch.putFloat(matrix.m30()).putFloat(matrix.m31()).putFloat(matrix.m32()).putFloat(matrix.m33());
    }

    private void closeTextures() {
        if (sceneView != null) { sceneView.close(); sceneView = null; }
        if (depthView != null) { depthView.close(); depthView = null; }
        if (reflectionView != null) { reflectionView.close(); reflectionView = null; }
        if (sceneCopy != null) { sceneCopy.close(); sceneCopy = null; }
        if (depthCopy != null) { depthCopy.close(); depthCopy = null; }
        if (reflectionTexture != null) { reflectionTexture.close(); reflectionTexture = null; }
        width = -1;
        height = -1;
    }

    @Override
    public void close() {
        closeTextures();
        if (uniformBuffer != null) { uniformBuffer.close(); uniformBuffer = null; }
        if (dummyVertexBuffer != null) { dummyVertexBuffer.close(); dummyVertexBuffer = null; }
        if (scratch != null) { MemoryUtil.memFree(scratch); scratch = null; }
        animationOriginNanos = 0L;
    }
}
