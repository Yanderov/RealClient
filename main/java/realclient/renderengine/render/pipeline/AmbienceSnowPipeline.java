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
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.gl.GpuSampler;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gl.UniformType;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.util.OptionalInt;

/** Depth-aware, camera-relative snowfall pass adapted from Silent's Ambience shader. */
@Environment(EnvType.CLIENT)
public final class AmbienceSnowPipeline implements AutoCloseable {
    private static final Identifier VERTEX_SHADER = Identifier.of("realclient", "core/atmospheric_fog");
    private static final BlendFunction REPLACE = new BlendFunction(
            SourceFactor.ONE, DestFactor.ZERO, SourceFactor.ONE, DestFactor.ZERO
    );
    private static final RenderPipeline SNOW_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.TRANSFORMS_AND_PROJECTION_SNIPPET)
                    .withLocation(Identifier.of("realclient", "pipeline/ambience_snow"))
                    .withVertexShader(VERTEX_SHADER)
                    .withFragmentShader(Identifier.of("realclient", "core/ambience_snow"))
                    .withVertexFormat(VertexFormats.EMPTY, VertexFormat.DrawMode.TRIANGLES)
                    .withUniform("SnowFrameData", UniformType.UNIFORM_BUFFER)
                    .withUniform("SnowUniforms", UniformType.UNIFORM_BUFFER)
                    .withSampler("DepthSampler")
                    .withBlend(REPLACE)
                    .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
                    .withDepthWrite(false).withCull(false).build()
    );
    private static final RenderPipeline COMPOSITE_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.TRANSFORMS_AND_PROJECTION_SNIPPET)
                    .withLocation(Identifier.of("realclient", "pipeline/ambience_snow_composite"))
                    .withVertexShader(VERTEX_SHADER)
                    .withFragmentShader(Identifier.of("realclient", "core/ambience_snow_composite"))
                    .withVertexFormat(VertexFormats.EMPTY, VertexFormat.DrawMode.TRIANGLES)
                    .withSampler("SceneSampler")
                    .withSampler("SnowSampler")
                    .withBlend(REPLACE)
                    .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
                    .withDepthWrite(false).withCull(false).build()
    );

    private static final int FRAME_UBO_SIZE = 192;
    private static final int SNOW_UBO_SIZE = 64;
    private static final Vector4f WHITE = new Vector4f(1, 1, 1, 1);
    private static final Vector3f ZERO = new Vector3f();
    private static final Matrix4f IDENTITY = new Matrix4f();

    private final Matrix4f inverseProjection = new Matrix4f();
    private final Matrix4f inverseView = new Matrix4f();
    private ByteBuffer frameData;
    private ByteBuffer snowData;
    private GpuBuffer frameUniform;
    private GpuBuffer snowUniform;
    private GpuBuffer dummyVertexBuffer;
    private GpuTexture sceneTexture;
    private GpuTexture depthTexture;
    private GpuTexture snowTexture;
    private GpuTextureView sceneView;
    private GpuTextureView depthView;
    private GpuTextureView snowView;
    private int width = -1;
    private int height = -1;
    private long startedAtNanos;

    public void render(MinecraftClient client, Matrix4f projection, Matrix4f view, Parameters settings) {
        if (client == null || client.world == null || client.player == null || settings == null) return;
        Framebuffer framebuffer = client.getFramebuffer();
        Camera camera = client.gameRenderer == null ? null : client.gameRenderer.getCamera();
        if (framebuffer == null || camera == null || framebuffer.getColorAttachment() == null
                || framebuffer.getDepthAttachment() == null) return;
        int frameWidth = framebuffer.textureWidth;
        int frameHeight = framebuffer.textureHeight;
        if (frameWidth <= 0 || frameHeight <= 0) return;

        ensureInitialized();
        ensureTextures(frameWidth, frameHeight);
        inverseProjection.set(projection).invert();
        inverseView.set(view).invert();
        long now = System.nanoTime();
        if (startedAtNanos == 0L) startedAtNanos = now;
        float time = (now - startedAtNanos) * 1.0E-9F;
        Vec3d cameraPos = camera.getCameraPos();
        float far = client.gameRenderer.getFarPlaneDistance();
        float angularPixel = 2.0F / Math.max(1.0F, Math.abs(projection.m11()) * frameHeight);
        CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
        encoder.copyTextureToTexture(framebuffer.getColorAttachment(), sceneTexture,
                0, 0, 0, 0, 0, frameWidth, frameHeight);
        encoder.copyTextureToTexture(framebuffer.getDepthAttachment(), depthTexture,
                0, 0, 0, 0, 0, frameWidth, frameHeight);
        writeUniforms(encoder, frameWidth, frameHeight, far, angularPixel, time, cameraPos, settings);
        GpuBufferSlice transforms = RenderSystem.getDynamicUniforms().write(
                RenderSystem.getModelViewMatrix(), WHITE, ZERO, IDENTITY);
        GpuSampler nearest = RenderSystem.getSamplerCache().get(FilterMode.NEAREST);
        GpuSampler linear = RenderSystem.getSamplerCache().get(FilterMode.LINEAR);

        try (RenderPass pass = encoder.createRenderPass(
                () -> "realclient:ambience_snow", snowView, OptionalInt.of(0x00000000))) {
            pass.setPipeline(SNOW_PIPELINE);
            pass.setVertexBuffer(0, dummyVertexBuffer);
            pass.bindTexture("DepthSampler", depthView, nearest);
            RenderSystem.bindDefaultUniforms(pass);
            pass.setUniform("DynamicTransforms", transforms);
            pass.setUniform("SnowFrameData", frameUniform);
            pass.setUniform("SnowUniforms", snowUniform);
            pass.draw(0, 6);
        }

        try (RenderPass pass = encoder.createRenderPass(
                () -> "realclient:ambience_snow_composite", framebuffer.getColorAttachmentView(), OptionalInt.empty())) {
            pass.setPipeline(COMPOSITE_PIPELINE);
            pass.setVertexBuffer(0, dummyVertexBuffer);
            pass.bindTexture("SceneSampler", sceneView, linear);
            pass.bindTexture("SnowSampler", snowView, linear);
            RenderSystem.bindDefaultUniforms(pass);
            pass.setUniform("DynamicTransforms", transforms);
            pass.draw(0, 6);
        }
    }

    private void ensureInitialized() {
        if (frameData != null) return;
        frameData = MemoryUtil.memAlloc(FRAME_UBO_SIZE);
        snowData = MemoryUtil.memAlloc(SNOW_UBO_SIZE);
        ByteBuffer dummy = MemoryUtil.memAlloc(4);
        dummy.putInt(0).flip();
        dummyVertexBuffer = RenderSystem.getDevice().createBuffer(
                () -> "realclient:ambience_snow_dummy", GpuBuffer.USAGE_VERTEX, dummy);
        MemoryUtil.memFree(dummy);
        frameUniform = createUniform("frame", FRAME_UBO_SIZE);
        snowUniform = createUniform("snow", SNOW_UBO_SIZE);
    }

    private GpuBuffer createUniform(String label, int size) {
        return RenderSystem.getDevice().createBuffer(
                () -> "realclient:ambience_snow_" + label,
                GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, size);
    }

    private void ensureTextures(int frameWidth, int frameHeight) {
        if (frameWidth == width && frameHeight == height && snowTexture != null) return;
        closeTextures();
        int sampled = GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING;
        sceneTexture = createTexture("scene", sampled, TextureFormat.RGBA8, frameWidth, frameHeight);
        depthTexture = createTexture("depth", sampled, TextureFormat.DEPTH32, frameWidth, frameHeight);
        snowTexture = createTexture("flakes",
                GpuTexture.USAGE_TEXTURE_BINDING | GpuTexture.USAGE_RENDER_ATTACHMENT,
                TextureFormat.RGBA8, Math.max(1, frameWidth / 2), Math.max(1, frameHeight / 2));
        sceneView = RenderSystem.getDevice().createTextureView(sceneTexture);
        depthView = RenderSystem.getDevice().createTextureView(depthTexture);
        snowView = RenderSystem.getDevice().createTextureView(snowTexture);
        width = frameWidth;
        height = frameHeight;
    }

    private GpuTexture createTexture(String label, int usage, TextureFormat format, int w, int h) {
        return RenderSystem.getDevice().createTexture(
                () -> "realclient:ambience_snow_" + label, usage, format, w, h, 1, 1);
    }

    private void writeUniforms(CommandEncoder encoder, int frameWidth, int frameHeight,
                               float far, float angularPixel, float time, Vec3d cameraPos,
                               Parameters settings) {
        frameData.clear();
        putMatrix(frameData, inverseProjection);
        putMatrix(frameData, inverseView);
        frameData.putFloat(frameWidth).putFloat(frameHeight).putFloat(far).putFloat(time);
        frameData.putFloat((float) cameraPos.x).putFloat((float) cameraPos.y)
                .putFloat((float) cameraPos.z).putFloat(time + 1.0F);
        frameData.putFloat(angularPixel).putFloat(0).putFloat(0).putFloat(0);
        frameData.putFloat(1.0F).putFloat(0).putFloat(settings.density()).putFloat(settings.speed());
        frameData.flip();
        encoder.writeToBuffer(frameUniform.slice(), frameData);

        snowData.clear();
        snowData.putFloat(settings.size()).putFloat(settings.variation()).putFloat(settings.opacity()).putFloat(settings.shape());
        snowData.putFloat(settings.wind()).putFloat(settings.windDirectionRadians())
                .putFloat(settings.gusts()).putFloat(settings.flutter());
        snowData.putFloat(settings.rotation()).putFloat(settings.softness())
                .putFloat(settings.nearBlur()).putFloat(settings.distance());
        snowData.putFloat(settings.red()).putFloat(settings.green()).putFloat(settings.blue())
                .putFloat(settings.quality());
        snowData.flip();
        encoder.writeToBuffer(snowUniform.slice(), snowData);
    }

    private static void putMatrix(ByteBuffer buffer, Matrix4f matrix) {
        buffer.putFloat(matrix.m00()).putFloat(matrix.m01()).putFloat(matrix.m02()).putFloat(matrix.m03());
        buffer.putFloat(matrix.m10()).putFloat(matrix.m11()).putFloat(matrix.m12()).putFloat(matrix.m13());
        buffer.putFloat(matrix.m20()).putFloat(matrix.m21()).putFloat(matrix.m22()).putFloat(matrix.m23());
        buffer.putFloat(matrix.m30()).putFloat(matrix.m31()).putFloat(matrix.m32()).putFloat(matrix.m33());
    }

    private void closeTextures() {
        if (sceneView != null) { sceneView.close(); sceneView = null; }
        if (depthView != null) { depthView.close(); depthView = null; }
        if (snowView != null) { snowView.close(); snowView = null; }
        if (sceneTexture != null) { sceneTexture.close(); sceneTexture = null; }
        if (depthTexture != null) { depthTexture.close(); depthTexture = null; }
        if (snowTexture != null) { snowTexture.close(); snowTexture = null; }
        width = height = -1;
    }

    @Override
    public void close() {
        closeTextures();
        if (frameUniform != null) { frameUniform.close(); frameUniform = null; }
        if (snowUniform != null) { snowUniform.close(); snowUniform = null; }
        if (dummyVertexBuffer != null) { dummyVertexBuffer.close(); dummyVertexBuffer = null; }
        if (frameData != null) { MemoryUtil.memFree(frameData); frameData = null; }
        if (snowData != null) { MemoryUtil.memFree(snowData); snowData = null; }
        startedAtNanos = 0L;
    }

    public record Parameters(float density, float speed, float size, float variation, float opacity,
                             float shape, float wind, float windDirectionRadians, float gusts,
                             float flutter, float rotation, float softness, float nearBlur,
                             float distance, float red, float green, float blue, float quality) { }
}
