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
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.textures.TextureFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.gl.GpuSampler;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gl.UniformType;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.util.OptionalInt;

public class KillEffectScanPipeline {
    private static final Identifier PIPELINE_ID = Identifier.of("realclient", "pipeline/killeffect_scan");
    private static final Identifier VERTEX_SHADER = Identifier.of("realclient", "core/killeffect_scan");
    private static final Identifier FRAGMENT_SHADER = Identifier.of("realclient", "core/killeffect_scan");

    private static final int UNIFORM_SIZE = 256;
    private static final Vector4f WHITE = new Vector4f(1.0F, 1.0F, 1.0F, 1.0F);
    private static final Vector3f ZERO = new Vector3f();
    private static final Matrix4f IDENTITY = new Matrix4f();

    private static final RenderPipeline PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.TRANSFORMS_AND_PROJECTION_SNIPPET)
                    .withLocation(PIPELINE_ID)
                    .withVertexShader(VERTEX_SHADER)
                    .withFragmentShader(FRAGMENT_SHADER)
                    .withVertexFormat(VertexFormats.EMPTY, VertexFormat.DrawMode.TRIANGLES)
                    .withUniform("ScanData", UniformType.UNIFORM_BUFFER)
                    .withSampler("DepthSampler")
                    .withBlend(BlendFunction.ADDITIVE)
                    .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
                    .withDepthWrite(false)
                    .withCull(false)
                    .build()
    );

    private GpuBuffer uniformBuffer;
    private GpuBuffer dummyVertexBuffer;
    private ByteBuffer dataBuffer;

    private GpuTexture depthCopyTexture;
    private GpuTextureView depthCopyTextureView;
    private int lastWidth = -1;
    private int lastHeight = -1;
    private boolean initialized = false;
    private final Matrix4f inverseProjection = new Matrix4f();
    private final Matrix4f inverseView = new Matrix4f();
    private Framebuffer frameFramebuffer;
    private CommandEncoder frameEncoder;
    private GpuBufferSlice frameDynamicTransforms;

    private void ensureInitialized() {
        if (initialized) return;
        this.dataBuffer = MemoryUtil.memAlloc(UNIFORM_SIZE);
        ByteBuffer dummyData = MemoryUtil.memAlloc(4);
        dummyData.putInt(0);
        dummyData.flip();
        this.dummyVertexBuffer = RenderSystem.getDevice().createBuffer(
                () -> "realclient:killeffect_scan_dummy_vertex", GpuBuffer.USAGE_VERTEX, dummyData);
        MemoryUtil.memFree(dummyData);
        this.uniformBuffer = RenderSystem.getDevice().createBuffer(
                () -> "realclient:killeffect_scan_uniform",
                GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, UNIFORM_SIZE);
        initialized = true;
    }

    private void ensureDepthTexture(int width, int height) {
        if (width == lastWidth && height == lastHeight && depthCopyTexture != null) return;
        cleanupDepthTexture();
        depthCopyTexture = RenderSystem.getDevice().createTexture(
                () -> "realclient:killeffect_scan_depth_copy",
                GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING,
                TextureFormat.DEPTH32, width, height, 1, 1);
        depthCopyTextureView = RenderSystem.getDevice().createTextureView(depthCopyTexture);
        lastWidth = width;
        lastHeight = height;
    }

    private void cleanupDepthTexture() {
        if (depthCopyTextureView != null) {
            depthCopyTextureView.close();
            depthCopyTextureView = null;
        }
        if (depthCopyTexture != null) {
            depthCopyTexture.close();
            depthCopyTexture = null;
        }
        lastWidth = -1;
        lastHeight = -1;
    }

    public boolean beginFrame(MinecraftClient mc, Matrix4f projection, Matrix4f view) {
        Framebuffer mainFb = mc.getFramebuffer();
        if (mainFb == null || mainFb.getColorAttachment() == null || mainFb.getDepthAttachment() == null) {
            frameFramebuffer = null;
            frameEncoder = null;
            return false;
        }

        int w = mainFb.textureWidth;
        int h = mainFb.textureHeight;
        if (w <= 0 || h <= 0) {
            frameFramebuffer = null;
            frameEncoder = null;
            return false;
        }

        ensureInitialized();
        ensureDepthTexture(w, h);
        inverseProjection.set(projection).invert();
        inverseView.set(view).invert();
        frameFramebuffer = mainFb;

        frameEncoder = RenderSystem.getDevice().createCommandEncoder();
        frameEncoder.copyTextureToTexture(mainFb.getDepthAttachment(), depthCopyTexture, 0, 0, 0, 0, 0, w, h);
        frameDynamicTransforms = RenderSystem.getDynamicUniforms().write(
                RenderSystem.getModelViewMatrix(), WHITE, ZERO, IDENTITY);
        return true;
    }

    public void renderWave(Vec3d cameraPos, Vec3d center, float radius, float width, float sharpness,
                           int outerColor, int midColor, int innerColor, int scanlineColor) {
        if (radius <= 0.0f || frameFramebuffer == null || frameEncoder == null
                || frameDynamicTransforms == null) return;

        prepareUniformData(inverseProjection, inverseView, cameraPos, radius, center, width,
                outerColor, midColor, innerColor, scanlineColor, sharpness);
        frameEncoder.writeToBuffer(uniformBuffer.slice(), dataBuffer);

        GpuSampler nearest = RenderSystem.getSamplerCache().get(FilterMode.NEAREST);
        GpuTextureView targetView = frameFramebuffer.getColorAttachmentView();

        try (RenderPass pass = frameEncoder.createRenderPass(() -> "realclient:killeffect_scan_pass", targetView, OptionalInt.empty())) {
            pass.setPipeline(PIPELINE);
            pass.setVertexBuffer(0, dummyVertexBuffer);
            pass.bindTexture("DepthSampler", depthCopyTextureView, nearest);
            RenderSystem.bindDefaultUniforms(pass);
            pass.setUniform("DynamicTransforms", frameDynamicTransforms);
            pass.setUniform("ScanData", uniformBuffer);
            pass.draw(0, 6);
        }
    }

    private void prepareUniformData(Matrix4f invProj, Matrix4f invView, Vec3d camPos, float radius,
                                    Vec3d center, float width, int outer, int mid, int inner, int scan, float sharpness) {
        dataBuffer.clear();
        putMatrix(dataBuffer, invProj);
        putMatrix(dataBuffer, invView);
        putVec4(dataBuffer, (float) camPos.x, (float) camPos.y, (float) camPos.z, radius);
        putVec4(dataBuffer, (float) center.x, (float) center.y, (float) center.z, Math.max(width, 1.0E-4f));
        putColor(dataBuffer, outer);
        putColor(dataBuffer, mid);
        putColor(dataBuffer, inner);
        putColor(dataBuffer, scan);
        putVec4(dataBuffer, sharpness, 0f, 0f, 0f);

        while (dataBuffer.position() < UNIFORM_SIZE) dataBuffer.putFloat(0f);
        dataBuffer.flip();
    }

    private static void putMatrix(ByteBuffer b, Matrix4f m) {
        b.putFloat(m.m00()).putFloat(m.m01()).putFloat(m.m02()).putFloat(m.m03());
        b.putFloat(m.m10()).putFloat(m.m11()).putFloat(m.m12()).putFloat(m.m13());
        b.putFloat(m.m20()).putFloat(m.m21()).putFloat(m.m22()).putFloat(m.m23());
        b.putFloat(m.m30()).putFloat(m.m31()).putFloat(m.m32()).putFloat(m.m33());
    }

    private static void putVec4(ByteBuffer b, float x, float y, float z, float w) {
        b.putFloat(x).putFloat(y).putFloat(z).putFloat(w);
    }

    private static void putColor(ByteBuffer b, int color) {
        b.putFloat((color >> 16 & 0xFF) / 255.0f);
        b.putFloat((color >> 8 & 0xFF) / 255.0f);
        b.putFloat((color & 0xFF) / 255.0f);
        b.putFloat((color >> 24 & 0xFF) / 255.0f);
    }

    public void close() {
        cleanupDepthTexture();
        if (uniformBuffer != null) { uniformBuffer.close(); uniformBuffer = null; }
        if (dummyVertexBuffer != null) { dummyVertexBuffer.close(); dummyVertexBuffer = null; }
        if (dataBuffer != null) { MemoryUtil.memFree(dataBuffer); dataBuffer = null; }
        initialized = false;
    }
}
