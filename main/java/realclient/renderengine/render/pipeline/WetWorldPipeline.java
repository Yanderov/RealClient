package realclient.renderengine.render.pipeline;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.Std140Builder;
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
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gl.UniformType;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.attribute.EnvironmentAttributeInterpolator;
import net.minecraft.world.attribute.EnvironmentAttributes;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;

/**
 * WetWorld ported line-by-line from Dimasik's Beautiful wet world ({@code Beautiful.render}):
 * single fullscreen pass with the {@code beautiful_wet_world} shader (depth-normal based mask,
 * screen-space reflection marching, sky/sun tint) driven by the 208-byte WetWorld uniform block:
 * ViewProj, InvViewProj, CamPosTime, SkyTintRefl, SunDirWet, RippleGloss, DistUp.
 *
 * <p>Yarn 1.21.11 equivalents for the Mojang 26.2 probes (verified via javap on the merged jar):
 * {@code EnvironmentAttributes.SKY_COLOR} -&gt; {@code SKY_COLOR_VISUAL} ({@code Integer}) and
 * {@code SUN_ANGLE} -&gt; {@code SUN_ANGLE_VISUAL} ({@code Float}, degrees; vanilla multiplies it by
 * PI/180 exactly like Dimasik), both read through
 * {@code Camera.getEnvironmentAttributeInterpolator().get(attribute, tickDelta)} — the direct
 * analogue of 26.2 {@code camera.attributeProbe().getValue(attribute, tickDelta)}.
 * {@code DimensionType.hasSkyLight()} exists as-is, reached via {@code world.getDimension()}.
 * The probe-failure fallbacks are kept from the source: sky (0.45, 0.6, 0.9), sun angle 0 degrees.
 */
@Environment(EnvType.CLIENT)
public final class WetWorldPipeline implements AutoCloseable {
    private static final Identifier VERTEX_SHADER = Identifier.of("realclient", "core/hands_fullscreen");
    private static final BlendFunction REPLACE = new BlendFunction(
            SourceFactor.ONE, DestFactor.ZERO, SourceFactor.ONE, DestFactor.ZERO
    );
    private static final RenderPipeline PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.TRANSFORMS_AND_PROJECTION_SNIPPET)
                    .withLocation(Identifier.of("realclient", "pipeline/beautiful_wet_world"))
                    .withVertexShader(VERTEX_SHADER)
                    .withFragmentShader(Identifier.of("realclient", "core/beautiful_wet_world"))
                    .withVertexFormat(VertexFormats.EMPTY, VertexFormat.DrawMode.TRIANGLES)
                    .withUniform("WetWorld", UniformType.UNIFORM_BUFFER)
                    .withSampler("SceneSampler")
                    .withSampler("DepthSampler")
                    .withBlend(REPLACE)
                    .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
                    .withDepthWrite(false).withCull(false).build()
    );

    private static final int UBO_SIZE = 208;
    /** Dimasik: {@code (float)(Math.PI / 180.0)} — degrees to radians for the sun angle probe. */
    private static final float DEG_TO_RAD = (float) (Math.PI / 180.0);

    private final Matrix4f viewProj = new Matrix4f();
    private final Matrix4f invViewProj = new Matrix4f();

    private ByteBuffer scratch;
    private GpuBuffer uniformBuffer;
    private GpuBuffer dummyVertexBuffer;
    private GpuTexture sceneCopy;
    private GpuTextureView sceneView;
    private int width = -1;
    private int height = -1;

    /**
     * @param reflection01 {@code otrazhenie / 100} (SkyTintRefl.w)
     * @param wetness01    {@code countVlagi / 100} (SunDirWet.w)
     * @param qualitySteps reflection marching steps: 14 (Низкое) / 24 (Среднее) / 40 (Высокое)
     * @param tickDelta    partial tick, fed to the sky/sun attribute probes like Dimasik's WorldRenderEvent value
     */
    public void render(MinecraftClient client, Matrix4f projection, Matrix4f view,
                       float reflection01, float wetness01, float qualitySteps, float tickDelta) {
        if (client == null || client.world == null || client.player == null || projection == null || view == null) return;
        // Dimasik onWorldRender gate: skip only when BOTH sliders are zero.
        if (reflection01 <= 0.0F && wetness01 <= 0.0F) return;
        Framebuffer framebuffer = client.getFramebuffer();
        if (framebuffer == null || framebuffer.getColorAttachmentView() == null
                || framebuffer.getDepthAttachmentView() == null) return;
        int frameWidth = framebuffer.textureWidth;
        int frameHeight = framebuffer.textureHeight;
        if (frameWidth <= 0 || frameHeight <= 0) return;

        Camera camera = client.gameRenderer.getCamera();
        if (camera == null) return;

        ensureInitialized();
        ensureTextures(frameWidth, frameHeight);

        viewProj.set(projection).mul(view);
        invViewProj.set(viewProj).invert();

        Vec3d cameraPos = camera.getCameraPos();
        float time = (float) (System.currentTimeMillis() % 3600000L) / 1000.0F;
        float[] skyColor = sampleSkyColor(camera, tickDelta);
        float[] sunVector = getSunVector(camera, tickDelta);
        boolean hasSkyLight = client.world.getDimension() != null && client.world.getDimension().hasSkyLight();

        scratch.clear();
        try (MemoryStack stack = MemoryStack.stackPush()) {
            ByteBuffer packed = Std140Builder.onStack(stack, UBO_SIZE)
                    .putMat4f(viewProj)
                    .putMat4f(invViewProj)
                    .putVec4((float) cameraPos.x, (float) cameraPos.y, (float) cameraPos.z, time)
                    .putVec4(skyColor[0], skyColor[1], skyColor[2], reflection01)
                    .putVec4(sunVector[0], sunVector[1], sunVector[2], wetness01)
                    .putVec4(0.35F, hasSkyLight ? 0.45F : 0.0F, qualitySteps, 0.98F)
                    .putVec4(24.0F, 1.0F, 0.0F, 0.0F)
                    .get();
            scratch.put(packed);
        }
        scratch.flip();

        CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
        encoder.copyTextureToTexture(framebuffer.getColorAttachment(), sceneCopy,
                0, 0, 0, 0, 0, frameWidth, frameHeight);
        encoder.writeToBuffer(uniformBuffer.slice(), scratch);

        var nearest = RenderSystem.getSamplerCache().get(FilterMode.NEAREST);
        try (RenderPass pass = encoder.createRenderPass(
                () -> "realclient:beautiful_wet_world", framebuffer.getColorAttachmentView(), OptionalInt.empty())) {
            pass.setPipeline(PIPELINE);
            pass.setVertexBuffer(0, dummyVertexBuffer);
            pass.setUniform("WetWorld", uniformBuffer.slice());
            pass.bindTexture("SceneSampler", sceneView, nearest);
            pass.bindTexture("DepthSampler", framebuffer.getDepthAttachmentView(), nearest);
            RenderSystem.bindDefaultUniforms(pass);
            pass.draw(0, 3);
        }
    }

    /** Dimasik sampleSkyColor: SKY_COLOR probe (Integer/Vector3f/Vector4f), fallback (0.45, 0.6, 0.9). */
    private float[] sampleSkyColor(Camera camera, float tickDelta) {
        float[] skyColor = new float[]{0.45F, 0.6F, 0.9F};

        try {
            EnvironmentAttributeInterpolator probe = camera.getEnvironmentAttributeInterpolator();
            Object value = probe.get(EnvironmentAttributes.SKY_COLOR_VISUAL, tickDelta);
            if (value instanceof Integer color) {
                skyColor[0] = (color >> 16 & 0xFF) / 255.0F;
                skyColor[1] = (color >> 8 & 0xFF) / 255.0F;
                skyColor[2] = (color & 0xFF) / 255.0F;
            } else if (value instanceof Vector3f vector) {
                skyColor[0] = vector.x;
                skyColor[1] = vector.y;
                skyColor[2] = vector.z;
            } else if (value instanceof Vector4f vector) {
                skyColor[0] = vector.x;
                skyColor[1] = vector.y;
                skyColor[2] = vector.z;
            }
        } catch (Throwable ignored) {
        }

        return skyColor;
    }

    /** Dimasik getSunVector: (-sin(sunAngleRad), cos(sunAngleRad), 0), sun angle probed in degrees. */
    private float[] getSunVector(Camera camera, float tickDelta) {
        float sunAngleDeg = 0.0F;

        try {
            Float value = camera.getEnvironmentAttributeInterpolator()
                    .get(EnvironmentAttributes.SUN_ANGLE_VISUAL, tickDelta);
            if (value != null) sunAngleDeg = value;
        } catch (Throwable ignored) {
        }

        float sunAngleRad = sunAngleDeg * DEG_TO_RAD;
        return new float[]{-MathHelper.sin(sunAngleRad), MathHelper.cos(sunAngleRad), 0.0F};
    }

    private void ensureInitialized() {
        if (scratch != null) return;
        scratch = MemoryUtil.memAlloc(UBO_SIZE);
        ByteBuffer dummy = MemoryUtil.memAlloc(4);
        dummy.putInt(0).flip();
        dummyVertexBuffer = RenderSystem.getDevice().createBuffer(
                () -> "realclient:wet_world_dummy", GpuBuffer.USAGE_VERTEX, dummy);
        MemoryUtil.memFree(dummy);
        uniformBuffer = RenderSystem.getDevice().createBuffer(
                () -> "realclient:beautiful_wet_world_ubo",
                GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, UBO_SIZE);
    }

    private void ensureTextures(int frameWidth, int frameHeight) {
        if (frameWidth == width && frameHeight == height && sceneCopy != null) return;
        closeTextures();
        int usage = GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING;
        sceneCopy = RenderSystem.getDevice().createTexture(
                () -> "realclient:beautiful_wet_world_scene", usage, TextureFormat.RGBA8, frameWidth, frameHeight, 1, 1);
        sceneView = RenderSystem.getDevice().createTextureView(sceneCopy);
        width = frameWidth;
        height = frameHeight;
    }

    private void closeTextures() {
        if (sceneView != null) { sceneView.close(); sceneView = null; }
        if (sceneCopy != null) { sceneCopy.close(); sceneCopy = null; }
        width = -1;
        height = -1;
    }

    @Override
    public void close() {
        closeTextures();
        if (uniformBuffer != null) { uniformBuffer.close(); uniformBuffer = null; }
        if (dummyVertexBuffer != null) { dummyVertexBuffer.close(); dummyVertexBuffer = null; }
        if (scratch != null) { MemoryUtil.memFree(scratch); scratch = null; }
    }
}
