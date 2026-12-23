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
import net.minecraft.client.render.VertexFormats;
import net.minecraft.util.Identifier;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.system.MemoryUtil;
import realclient.module.impl.visuals.world.AtmosphericFogEnvironment;

import java.nio.ByteBuffer;
import java.util.OptionalInt;

/** Frosts upward-facing world surfaces using the shared terrain-height map. */
@Environment(EnvType.CLIENT)
public final class AmbienceFrostPipeline implements AutoCloseable {
    private static final Identifier VERTEX_SHADER = Identifier.of("realclient", "core/atmospheric_fog");
    private static final BlendFunction REPLACE = new BlendFunction(
            SourceFactor.ONE, DestFactor.ZERO, SourceFactor.ONE, DestFactor.ZERO
    );
    private static final RenderPipeline PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.TRANSFORMS_AND_PROJECTION_SNIPPET)
                    .withLocation(Identifier.of("realclient", "pipeline/ambience_frost"))
                    .withVertexShader(VERTEX_SHADER)
                    .withFragmentShader(Identifier.of("realclient", "core/ambience_frost"))
                    .withVertexFormat(VertexFormats.EMPTY, VertexFormat.DrawMode.TRIANGLES)
                    .withUniform("FrostData", UniformType.UNIFORM_BUFFER)
                    .withSampler("SceneSampler")
                    .withSampler("DepthSampler")
                    .withSampler("HeightSampler")
                    .withBlend(REPLACE)
                    .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
                    .withDepthWrite(false).withCull(false).build()
    );
    private static final int UBO_SIZE = 176;
    private static final Vector4f WHITE = new Vector4f(1, 1, 1, 1);
    private static final Vector3f ZERO = new Vector3f();
    private static final Matrix4f IDENTITY = new Matrix4f();

    private final Matrix4f inverseProjection = new Matrix4f();
    private final Matrix4f inverseView = new Matrix4f();
    private ByteBuffer data;
    private GpuBuffer uniform;
    private GpuBuffer dummyVertex;
    private GpuTexture sceneTexture;
    private GpuTexture depthTexture;
    private GpuTextureView sceneView;
    private GpuTextureView depthView;
    private int width = -1;
    private int height = -1;
    private long startedAtNanos;

    public void apply(MinecraftClient client, Matrix4f projection, Matrix4f view,
                      AtmosphericFogEnvironment.Snapshot environment, float amount) {
        if (client == null || client.world == null || client.player == null || environment == null
                || environment.textureView() == null) return;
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
        if (startedAtNanos == 0L) startedAtNanos = now;

        CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
        encoder.copyTextureToTexture(framebuffer.getColorAttachment(), sceneTexture,
                0, 0, 0, 0, 0, frameWidth, frameHeight);
        encoder.copyTextureToTexture(framebuffer.getDepthAttachment(), depthTexture,
                0, 0, 0, 0, 0, frameWidth, frameHeight);
        writeUniform(encoder, projection, frameWidth, frameHeight, amount, now, environment);
        GpuBufferSlice transforms = RenderSystem.getDynamicUniforms().write(
                RenderSystem.getModelViewMatrix(), WHITE, ZERO, IDENTITY);
        GpuSampler linear = RenderSystem.getSamplerCache().get(FilterMode.LINEAR);
        GpuSampler nearest = RenderSystem.getSamplerCache().get(FilterMode.NEAREST);
        try (RenderPass pass = encoder.createRenderPass(
                () -> "realclient:ambience_frost", framebuffer.getColorAttachmentView(), OptionalInt.empty())) {
            pass.setPipeline(PIPELINE);
            pass.setVertexBuffer(0, dummyVertex);
            pass.bindTexture("SceneSampler", sceneView, linear);
            pass.bindTexture("DepthSampler", depthView, nearest);
            pass.bindTexture("HeightSampler", environment.textureView(), nearest);
            RenderSystem.bindDefaultUniforms(pass);
            pass.setUniform("DynamicTransforms", transforms);
            pass.setUniform("FrostData", uniform);
            pass.draw(0, 6);
        }
    }

    private void ensureInitialized() {
        if (data != null) return;
        data = MemoryUtil.memAlloc(UBO_SIZE);
        ByteBuffer dummy = MemoryUtil.memAlloc(4);
        dummy.putInt(0).flip();
        dummyVertex = RenderSystem.getDevice().createBuffer(
                () -> "realclient:ambience_frost_dummy", GpuBuffer.USAGE_VERTEX, dummy);
        MemoryUtil.memFree(dummy);
        uniform = RenderSystem.getDevice().createBuffer(
                () -> "realclient:ambience_frost_ubo",
                GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, UBO_SIZE);
    }

    private void ensureTextures(int frameWidth, int frameHeight) {
        if (frameWidth == width && frameHeight == height && sceneTexture != null) return;
        closeTextures();
        int sampled = GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING;
        sceneTexture = createTexture("scene", sampled, TextureFormat.RGBA8, frameWidth, frameHeight);
        depthTexture = createTexture("depth", sampled, TextureFormat.DEPTH32, frameWidth, frameHeight);
        sceneView = RenderSystem.getDevice().createTextureView(sceneTexture);
        depthView = RenderSystem.getDevice().createTextureView(depthTexture);
        width = frameWidth;
        height = frameHeight;
    }

    private GpuTexture createTexture(String name, int usage, TextureFormat format, int w, int h) {
        return RenderSystem.getDevice().createTexture(
                () -> "realclient:ambience_frost_" + name, usage, format, w, h, 1, 1);
    }

    private void writeUniform(CommandEncoder encoder, Matrix4f projection, int frameWidth,
                              int frameHeight, float amount, long now,
                              AtmosphericFogEnvironment.Snapshot environment) {
        data.clear();
        putMatrix(inverseProjection);
        putMatrix(inverseView);
        data.putFloat(frameWidth).putFloat(frameHeight).putFloat(256.0F)
                .putFloat((now - startedAtNanos) * 1.0E-9F);
        data.putFloat(environment.originX()).putFloat(environment.originZ())
                .putFloat(environment.span()).putFloat(environment.bottomY());
        data.putFloat(environment.worldHeight()).putFloat(amount)
                .putFloat(1.0F / Math.max(1.0F, projection.m11())).putFloat(0.0F);
        data.flip();
        encoder.writeToBuffer(uniform.slice(), data);
    }

    private void putMatrix(Matrix4f matrix) {
        data.putFloat(matrix.m00()).putFloat(matrix.m01()).putFloat(matrix.m02()).putFloat(matrix.m03());
        data.putFloat(matrix.m10()).putFloat(matrix.m11()).putFloat(matrix.m12()).putFloat(matrix.m13());
        data.putFloat(matrix.m20()).putFloat(matrix.m21()).putFloat(matrix.m22()).putFloat(matrix.m23());
        data.putFloat(matrix.m30()).putFloat(matrix.m31()).putFloat(matrix.m32()).putFloat(matrix.m33());
    }

    private void closeTextures() {
        if (sceneView != null) { sceneView.close(); sceneView = null; }
        if (depthView != null) { depthView.close(); depthView = null; }
        if (sceneTexture != null) { sceneTexture.close(); sceneTexture = null; }
        if (depthTexture != null) { depthTexture.close(); depthTexture = null; }
        width = height = -1;
    }

    @Override
    public void close() {
        closeTextures();
        if (uniform != null) { uniform.close(); uniform = null; }
        if (dummyVertex != null) { dummyVertex.close(); dummyVertex = null; }
        if (data != null) { MemoryUtil.memFree(data); data = null; }
        startedAtNanos = 0L;
    }
}
