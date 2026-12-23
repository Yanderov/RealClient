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
import realclient.module.impl.visuals.world.AtmosphericFogController.WeatherSnapshot;
import realclient.module.impl.visuals.world.AtmosphericFogEnvironment.Snapshot;

import java.nio.ByteBuffer;
import java.util.OptionalInt;

@Environment(EnvType.CLIENT)
public final class AtmosphericFogPipeline implements AutoCloseable {
    private static final Identifier FULLSCREEN_VERTEX = Identifier.of("realclient", "core/atmospheric_fog");
    private static final BlendFunction REPLACE = new BlendFunction(
            SourceFactor.ONE, DestFactor.ZERO, SourceFactor.ONE, DestFactor.ZERO
    );
    private static final int VOLUME_UBO_SIZE = 384;
    private static final int TEMPORAL_UBO_SIZE = 256;
    private static final int COMPOSITE_UBO_SIZE = 208;

    private static final RenderPipeline VOLUME_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.TRANSFORMS_AND_PROJECTION_SNIPPET)
                    .withLocation(Identifier.of("realclient", "pipeline/atmospheric_fog_volume"))
                    .withVertexShader(FULLSCREEN_VERTEX)
                    .withFragmentShader(Identifier.of("realclient", "core/atmospheric_fog"))
                    .withVertexFormat(VertexFormats.EMPTY, VertexFormat.DrawMode.TRIANGLES)
                    .withUniform("FogVolumeData", UniformType.UNIFORM_BUFFER)
                    .withSampler("DepthSampler")
                    .withSampler("EnvironmentSampler")
                    .withBlend(REPLACE)
                    .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
                    .withDepthWrite(false).withCull(false).build()
    );

    private static final RenderPipeline TEMPORAL_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.TRANSFORMS_AND_PROJECTION_SNIPPET)
                    .withLocation(Identifier.of("realclient", "pipeline/atmospheric_fog_temporal"))
                    .withVertexShader(FULLSCREEN_VERTEX)
                    .withFragmentShader(Identifier.of("realclient", "core/atmospheric_fog_temporal"))
                    .withVertexFormat(VertexFormats.EMPTY, VertexFormat.DrawMode.TRIANGLES)
                    .withUniform("FogTemporalData", UniformType.UNIFORM_BUFFER)
                    .withSampler("CurrentSampler")
                    .withSampler("HistorySampler")
                    .withSampler("DepthSampler")
                    .withBlend(REPLACE)
                    .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
                    .withDepthWrite(false).withCull(false).build()
    );

    private static final RenderPipeline COMPOSITE_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.TRANSFORMS_AND_PROJECTION_SNIPPET)
                    .withLocation(Identifier.of("realclient", "pipeline/atmospheric_fog_composite"))
                    .withVertexShader(FULLSCREEN_VERTEX)
                    .withFragmentShader(Identifier.of("realclient", "core/atmospheric_fog_composite"))
                    .withVertexFormat(VertexFormats.EMPTY, VertexFormat.DrawMode.TRIANGLES)
                    .withUniform("FogCompositeData", UniformType.UNIFORM_BUFFER)
                    .withSampler("SceneSampler")
                    .withSampler("DepthSampler")
                    .withSampler("VolumeSampler")
                    .withBlend(REPLACE)
                    .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
                    .withDepthWrite(false).withCull(false).build()
    );

    private static final Vector4f WHITE = new Vector4f(1.0F, 1.0F, 1.0F, 1.0F);
    private static final Vector3f ZERO = new Vector3f();
    private static final Matrix4f IDENTITY = new Matrix4f();

    private GpuBuffer dummyVertexBuffer;
    private GpuBuffer volumeUbo;
    private GpuBuffer temporalUbo;
    private GpuBuffer compositeUbo;
    private ByteBuffer scratch;

    private GpuTexture sceneCopy;
    private GpuTexture depthCopy;
    private GpuTexture volumeCurrent;
    private GpuTexture historyA;
    private GpuTexture historyB;
    private GpuTextureView sceneView;
    private GpuTextureView depthView;
    private GpuTextureView volumeView;
    private GpuTextureView historyAView;
    private GpuTextureView historyBView;

    private int fullWidth = -1;
    private int fullHeight = -1;
    private int volumeWidth = -1;
    private int volumeHeight = -1;
    private int lastQuality = -1;
    private long frameIndex;
    private long lastApplyNanos;
    private long animationOriginNanos;
    private boolean historyValid;
    private boolean writeHistoryA = true;
    private Object worldIdentity;
    private Vec3d previousCameraPos = Vec3d.ZERO;
    private float previousYaw;
    private float previousPitch;
    private final Matrix4f previousViewProjection = new Matrix4f();
    private final Matrix4f previousProjection = new Matrix4f();
    private final Matrix4f inverseProjection = new Matrix4f();
    private final Matrix4f inverseView = new Matrix4f();
    private final Matrix4f currentViewProjection = new Matrix4f();
    private final Vector4f lightView = new Vector4f();
    private final Vector4f lightClip = new Vector4f();
    private boolean initialized;

    public void apply(MinecraftClient client, Camera camera, Matrix4f projection, Matrix4f view,
                      float tickDelta, int fogType, int quality, Parameters parameters,
                      WeatherSnapshot weather, Snapshot environment) {
        if (client == null || camera == null || client.world == null || client.player == null) return;
        if (client.gameRenderer != null && client.gameRenderer.isRenderingPanorama()) return;
        Framebuffer framebuffer = client.getFramebuffer();
        if (framebuffer == null || framebuffer.getColorAttachment() == null
                || framebuffer.getDepthAttachment() == null || environment == null
                || environment.textureView() == null) return;

        int width = framebuffer.textureWidth;
        int height = framebuffer.textureHeight;
        if (width <= 0 || height <= 0) return;
        int lowWidth = quality <= 1 ? Math.max(1, width / 2)
                : quality == 2 ? Math.max(1, width * 2 / 3)
                : Math.max(1, width * 3 / 4);
        int lowHeight = quality <= 1 ? Math.max(1, height / 2)
                : quality == 2 ? Math.max(1, height * 2 / 3)
                : Math.max(1, height * 3 / 4);

        ensureInitialized();
        ensureTextures(width, height, lowWidth, lowHeight);
        invalidateHistoryIfNeeded(client, camera, projection, quality);

        Matrix4f invProjection = inverseProjection.set(projection).invert();
        Matrix4f invView = inverseView.set(view).invert();
        Matrix4f currentViewProjection = this.currentViewProjection.set(projection).mul(view);
        Vec3d cameraPos = camera.getCameraPos();
        float farPlane = Math.max(parameters.farDistance(), client.gameRenderer.getFarPlaneDistance());
        float nearPlane = 0.05F;
        long frameNanos = System.nanoTime();
        if (animationOriginNanos == 0L) animationOriginNanos = frameNanos;

        float time = (float) ((frameNanos - animationOriginNanos) * 1.0E-9);

        CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
        encoder.copyTextureToTexture(framebuffer.getColorAttachment(), sceneCopy, 0, 0, 0, 0, 0, width, height);
        encoder.copyTextureToTexture(framebuffer.getDepthAttachment(), depthCopy, 0, 0, 0, 0, 0, width, height);

        writeVolumeUbo(encoder, invProjection, invView, cameraPos, nearPlane, farPlane,
                time, tickDelta, fogType, quality, parameters, weather, environment);
        writeTemporalUbo(encoder, invProjection, invView, cameraPos, farPlane, parameters.temporalStability());
        writeCompositeUbo(encoder, projection, view, invProjection, invView,
                farPlane, fogType, time, parameters);

        GpuSampler nearest = RenderSystem.getSamplerCache().get(FilterMode.NEAREST);
        GpuSampler linear = RenderSystem.getSamplerCache().get(FilterMode.LINEAR);
        GpuBufferSlice transforms = RenderSystem.getDynamicUniforms().write(
                RenderSystem.getModelViewMatrix(), WHITE, ZERO, IDENTITY
        );

        try (RenderPass pass = encoder.createRenderPass(
                () -> "realclient:atmospheric_fog_volume", volumeView, OptionalInt.of(0))) {
            pass.setPipeline(VOLUME_PIPELINE);
            pass.setVertexBuffer(0, dummyVertexBuffer);
            pass.bindTexture("DepthSampler", depthView, nearest);
            pass.bindTexture("EnvironmentSampler", environment.textureView(), linear);
            RenderSystem.bindDefaultUniforms(pass);
            pass.setUniform("DynamicTransforms", transforms);
            pass.setUniform("FogVolumeData", volumeUbo);
            pass.draw(0, 6);
        }

        GpuTextureView historySource = writeHistoryA ? historyBView : historyAView;
        GpuTextureView historyTarget = writeHistoryA ? historyAView : historyBView;
        try (RenderPass pass = encoder.createRenderPass(
                () -> "realclient:atmospheric_fog_temporal", historyTarget, OptionalInt.of(0))) {
            pass.setPipeline(TEMPORAL_PIPELINE);
            pass.setVertexBuffer(0, dummyVertexBuffer);
            pass.bindTexture("CurrentSampler", volumeView, linear);
            pass.bindTexture("HistorySampler", historySource, linear);
            pass.bindTexture("DepthSampler", depthView, nearest);
            RenderSystem.bindDefaultUniforms(pass);
            pass.setUniform("DynamicTransforms", transforms);
            pass.setUniform("FogTemporalData", temporalUbo);
            pass.draw(0, 6);
        }

        try (RenderPass pass = encoder.createRenderPass(
                () -> "realclient:atmospheric_fog_composite",
                framebuffer.getColorAttachmentView(), OptionalInt.empty())) {
            pass.setPipeline(COMPOSITE_PIPELINE);
            pass.setVertexBuffer(0, dummyVertexBuffer);
            pass.bindTexture("SceneSampler", sceneView, linear);
            pass.bindTexture("DepthSampler", depthView, nearest);

            pass.bindTexture("VolumeSampler", historyTarget, nearest);
            RenderSystem.bindDefaultUniforms(pass);
            pass.setUniform("DynamicTransforms", transforms);
            pass.setUniform("FogCompositeData", compositeUbo);
            pass.draw(0, 6);
        }

        writeHistoryA = !writeHistoryA;
        historyValid = true;
        frameIndex++;
        lastApplyNanos = frameNanos;
        lastQuality = quality;
        worldIdentity = client.world;
        previousCameraPos = cameraPos;
        previousYaw = camera.getYaw();
        previousPitch = camera.getPitch();
        previousViewProjection.set(currentViewProjection);
        previousProjection.set(projection);
    }

    private void invalidateHistoryIfNeeded(MinecraftClient client, Camera camera,
                                           Matrix4f projection, int quality) {
        long now = System.nanoTime();
        Vec3d position = camera.getCameraPos();
        boolean stale = lastApplyNanos == 0L || now - lastApplyNanos > 2_000_000_000L;
        boolean movedFar = historyValid && position.squaredDistanceTo(previousCameraPos) > 64.0;
        boolean rotatedFar = historyValid
                && (angleDistance(camera.getYaw(), previousYaw) > 75.0F
                || Math.abs(camera.getPitch() - previousPitch) > 55.0F);
        boolean projectionChanged = historyValid && matrixDistance(projection, previousProjection) > 0.35F;
        if (worldIdentity != client.world || stale || movedFar || rotatedFar
                || projectionChanged || quality != lastQuality) {
            resetHistory();
        }
    }

    private void writeVolumeUbo(CommandEncoder encoder, Matrix4f invProjection, Matrix4f invView,
                                Vec3d cameraPos, float nearPlane, float farPlane,
                                float time, float tickDelta, int fogType, int quality,
                                Parameters p, WeatherSnapshot w, Snapshot e) {
        scratch.clear();
        putMatrix(scratch, invProjection);
        putMatrix(scratch, invView);
        putVec4(scratch, volumeWidth, volumeHeight, time, frameIndex & 7L);
        putVec4(scratch, (float) cameraPos.x, (float) cameraPos.y, (float) cameraPos.z, nearPlane);
        putVec4(scratch, p.nearDistance(), p.farDistance(), p.density(), fogType);
        putVec4(scratch, p.cloudScale(), p.coverage(), p.windStrength(), p.skyLuminance());
        putVec4(scratch, p.groundWeight(), p.middleWeight(), p.upperWeight(), quality);
        putVec4(scratch, p.groundThickness(), p.middleHeight(), p.middleThickness(), p.upperHeight());
        putVec4(scratch, p.upperThickness(), p.scattering(), farPlane, e.indoorFactor());
        putVec4(scratch, w.windX(), w.windZ(), w.front(), w.wave());
        putVec4(scratch, w.calm(), w.vortexStrength(), w.hurricaneStrength(), p.eventStrength());
        putVec4(scratch, w.vortexX(), w.vortexY(), w.vortexZ(), w.vortexRadius());
        putVec4(scratch, w.spin(), w.immersion(), p.activity(), tickDelta);
        putVec4(scratch, e.originX(), e.originZ(), e.span(), e.bottomY());
        putVec4(scratch, e.worldHeight(), 0.0F, 0.0F, 0.0F);
        putVec4(scratch, p.scatteringHeight(), p.lightRays(), p.softness(), p.rainbow() ? 1.0F : 0.0F);
        putVec4(scratch, p.sunDirectionX(), p.sunDirectionY(), p.sunDirectionZ(), 0.0F);
        putVec4(scratch, w.flowX(), w.flowY(), w.flowZ(), 0.0F);
        scratch.flip();
        encoder.writeToBuffer(volumeUbo.slice(), scratch);
    }

    private void writeTemporalUbo(CommandEncoder encoder, Matrix4f invProjection, Matrix4f invView,
                                  Vec3d cameraPos, float farPlane, float stability) {
        scratch.clear();
        putMatrix(scratch, invProjection);
        putMatrix(scratch, invView);
        putMatrix(scratch, previousViewProjection);
        putVec4(scratch, (float) cameraPos.x, (float) cameraPos.y, (float) cameraPos.z, farPlane);
        putVec4(scratch, (float) previousCameraPos.x, (float) previousCameraPos.y,
                (float) previousCameraPos.z, historyValid ? stability : 0.0F);
        putVec4(scratch, volumeWidth, volumeHeight, fullWidth, fullHeight);
        putVec4(scratch, historyValid ? 1.0F : 0.0F, frameIndex & 7L, 0.010F, 0.0F);
        scratch.flip();
        encoder.writeToBuffer(temporalUbo.slice(), scratch);
    }

    private void writeCompositeUbo(CommandEncoder encoder, Matrix4f projection, Matrix4f view,
                                   Matrix4f invProjection, Matrix4f invView,
                                   float farPlane, int fogType, float time, Parameters parameters) {
        scratch.clear();
        putMatrix(scratch, invProjection);
        putMatrix(scratch, invView);
        putVec4(scratch, fullWidth, fullHeight, farPlane, parameters.depthMap() ? 1.0F : 0.0F);
        putVec4(scratch, volumeWidth, volumeHeight, fogType, 0.0F);
        putVec4(scratch, parameters.tintRed(), parameters.tintGreen(), parameters.tintBlue(), parameters.tintMode());
        putVec4(scratch, parameters.lightRays(), parameters.softness(), parameters.scatteringHeight(),
                parameters.rainbow() ? 1.0F : 0.0F);
        Vector4f lightView = this.lightView.set(
                parameters.sunDirectionX(), parameters.sunDirectionY(), parameters.sunDirectionZ(), 0.0F);
        view.transform(lightView);
        lightView.mul(1024.0F);
        lightView.w = 1.0F;
        Vector4f lightClip = projection.transform(lightView, this.lightClip);
        float sourceVisible = lightClip.w > 0.001F ? 1.0F : 0.0F;
        float inverseW = sourceVisible > 0.5F ? 1.0F / lightClip.w : 0.0F;
        float sourceX = lightClip.x * inverseW * 0.5F + 0.5F;
        float sourceY = lightClip.y * inverseW * 0.5F + 0.5F;
        if (sourceVisible > 0.5F) {
            float outside = Math.max(
                    Math.max(-sourceX, sourceX - 1.0F),
                    Math.max(-sourceY, sourceY - 1.0F)
            );
            sourceVisible = 1.0F - smoothstep(0.06F, 0.38F, outside);
        }
        putVec4(scratch, sourceX, sourceY, sourceVisible, time);
        scratch.flip();
        encoder.writeToBuffer(compositeUbo.slice(), scratch);
    }

    private void ensureInitialized() {
        if (initialized) return;
        scratch = MemoryUtil.memAlloc(VOLUME_UBO_SIZE);
        ByteBuffer dummy = MemoryUtil.memAlloc(4);
        dummy.putInt(0).flip();
        dummyVertexBuffer = RenderSystem.getDevice().createBuffer(
                () -> "realclient:atmospheric_fog_dummy", GpuBuffer.USAGE_VERTEX, dummy
        );
        MemoryUtil.memFree(dummy);
        volumeUbo = createUniform("volume", VOLUME_UBO_SIZE);
        temporalUbo = createUniform("temporal", TEMPORAL_UBO_SIZE);
        compositeUbo = createUniform("composite", COMPOSITE_UBO_SIZE);
        initialized = true;
    }

    private GpuBuffer createUniform(String name, int size) {
        return RenderSystem.getDevice().createBuffer(
                () -> "realclient:atmospheric_fog_" + name + "_ubo",
                GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, size
        );
    }

    private void ensureTextures(int width, int height, int lowWidth, int lowHeight) {
        if (sceneCopy != null && fullWidth == width && fullHeight == height
                && volumeWidth == lowWidth && volumeHeight == lowHeight) return;
        closeTextures();
        int sampled = GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING;
        int target = GpuTexture.USAGE_TEXTURE_BINDING | GpuTexture.USAGE_RENDER_ATTACHMENT;
        sceneCopy = createTexture("scene", sampled, TextureFormat.RGBA8, width, height);
        depthCopy = createTexture("depth", sampled, TextureFormat.DEPTH32, width, height);
        volumeCurrent = createTexture("current", target, TextureFormat.RGBA8, lowWidth, lowHeight);
        historyA = createTexture("history_a", target, TextureFormat.RGBA8, lowWidth, lowHeight);
        historyB = createTexture("history_b", target, TextureFormat.RGBA8, lowWidth, lowHeight);
        sceneView = RenderSystem.getDevice().createTextureView(sceneCopy);
        depthView = RenderSystem.getDevice().createTextureView(depthCopy);
        volumeView = RenderSystem.getDevice().createTextureView(volumeCurrent);
        historyAView = RenderSystem.getDevice().createTextureView(historyA);
        historyBView = RenderSystem.getDevice().createTextureView(historyB);
        fullWidth = width;
        fullHeight = height;
        volumeWidth = lowWidth;
        volumeHeight = lowHeight;
        resetHistory();
    }

    private GpuTexture createTexture(String name, int usage, TextureFormat format, int width, int height) {
        return RenderSystem.getDevice().createTexture(
                () -> "realclient:atmospheric_fog_" + name,
                usage, format, width, height, 1, 1
        );
    }

    public void resetHistory() {
        historyValid = false;
        writeHistoryA = true;
        frameIndex = 0L;
    }

    private static float angleDistance(float a, float b) {
        float delta = (a - b) % 360.0F;
        if (delta > 180.0F) delta -= 360.0F;
        if (delta < -180.0F) delta += 360.0F;
        return Math.abs(delta);
    }

    private static float smoothstep(float edge0, float edge1, float value) {
        float t = Math.max(0.0F, Math.min(1.0F, (value - edge0) / (edge1 - edge0)));
        return t * t * (3.0F - 2.0F * t);
    }

    private static float matrixDistance(Matrix4f a, Matrix4f b) {
        return Math.abs(a.m00() - b.m00()) + Math.abs(a.m11() - b.m11())
                + Math.abs(a.m22() - b.m22()) + Math.abs(a.m32() - b.m32());
    }

    private static void putMatrix(ByteBuffer buffer, Matrix4f matrix) {
        buffer.putFloat(matrix.m00()).putFloat(matrix.m01()).putFloat(matrix.m02()).putFloat(matrix.m03());
        buffer.putFloat(matrix.m10()).putFloat(matrix.m11()).putFloat(matrix.m12()).putFloat(matrix.m13());
        buffer.putFloat(matrix.m20()).putFloat(matrix.m21()).putFloat(matrix.m22()).putFloat(matrix.m23());
        buffer.putFloat(matrix.m30()).putFloat(matrix.m31()).putFloat(matrix.m32()).putFloat(matrix.m33());
    }

    private static void putVec4(ByteBuffer buffer, double x, double y, double z, double w) {
        buffer.putFloat((float) x).putFloat((float) y).putFloat((float) z).putFloat((float) w);
    }

    private void closeTextures() {
        if (sceneView != null) { sceneView.close(); sceneView = null; }
        if (depthView != null) { depthView.close(); depthView = null; }
        if (volumeView != null) { volumeView.close(); volumeView = null; }
        if (historyAView != null) { historyAView.close(); historyAView = null; }
        if (historyBView != null) { historyBView.close(); historyBView = null; }
        if (sceneCopy != null) { sceneCopy.close(); sceneCopy = null; }
        if (depthCopy != null) { depthCopy.close(); depthCopy = null; }
        if (volumeCurrent != null) { volumeCurrent.close(); volumeCurrent = null; }
        if (historyA != null) { historyA.close(); historyA = null; }
        if (historyB != null) { historyB.close(); historyB = null; }
        fullWidth = fullHeight = volumeWidth = volumeHeight = -1;
        resetHistory();
    }

    @Override
    public void close() {
        closeTextures();
        if (dummyVertexBuffer != null) { dummyVertexBuffer.close(); dummyVertexBuffer = null; }
        if (volumeUbo != null) { volumeUbo.close(); volumeUbo = null; }
        if (temporalUbo != null) { temporalUbo.close(); temporalUbo = null; }
        if (compositeUbo != null) { compositeUbo.close(); compositeUbo = null; }
        if (scratch != null) { MemoryUtil.memFree(scratch); scratch = null; }
        animationOriginNanos = 0L;
        initialized = false;
    }

    public record Parameters(
            float density, float nearDistance, float farDistance,
            float cloudScale, float coverage, float activity,
            float groundWeight, float groundThickness,
            float middleWeight, float middleHeight, float middleThickness,
            float upperWeight, float upperHeight, float upperThickness,
            float scattering, float windStrength, float eventStrength,
            float temporalStability, float skyLuminance, boolean depthMap,
            float scatteringHeight, float lightRays, float softness, boolean rainbow,
            float tintRed, float tintGreen, float tintBlue, float tintMode,
            float sunDirectionX, float sunDirectionY, float sunDirectionZ
    ) {
    }
}
