package vesence.renderengine.render.pipeline;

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
import net.minecraft.client.render.VertexFormats;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;

/**
 * WetWorld ported from Dimasik's Beautiful wet world: single fullscreen pass with the
 * {@code beautiful_wet_world} shader (depth-normal based mask, screen-space reflection
 * marching, sky/sun tint from the 208-byte WetWorld uniform block).
 */
@Environment(EnvType.CLIENT)
public final class WetWorldPipeline implements AutoCloseable {
    private static final Identifier VERTEX_SHADER = Identifier.of("vesence", "core/hands_fullscreen");
    private static final BlendFunction REPLACE = new BlendFunction(
            SourceFactor.ONE, DestFactor.ZERO, SourceFactor.ONE, DestFactor.ZERO
    );
    private static final RenderPipeline PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.TRANSFORMS_AND_PROJECTION_SNIPPET)
                    .withLocation(Identifier.of("vesence", "pipeline/beautiful_wet_world"))
                    .withVertexShader(VERTEX_SHADER)
                    .withFragmentShader(Identifier.of("vesence", "core/beautiful_wet_world"))
                    .withVertexFormat(VertexFormats.EMPTY, VertexFormat.DrawMode.TRIANGLES)
                    .withUniform("WetWorld", UniformType.UNIFORM_BUFFER)
                    .withSampler("SceneSampler")
                    .withSampler("DepthSampler")
                    .withBlend(REPLACE)
                    .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
                    .withDepthWrite(false).withCull(false).build()
    );

    private static final int UBO_SIZE = 208;

    private final Matrix4f viewProj = new Matrix4f();
    private final Matrix4f invViewProj = new Matrix4f();

    private ByteBuffer scratch;
    private GpuBuffer uniformBuffer;
    private GpuBuffer dummyVertexBuffer;
    private GpuTexture sceneCopy;
    private GpuTextureView sceneView;
    private int width = -1;
    private int height = -1;

    public void render(MinecraftClient client, Matrix4f projection, Matrix4f view,
                       float strength, float roughness, boolean wetSurface, float rain) {
        if (client == null || client.world == null || client.player == null || projection == null || view == null) return;
        Framebuffer framebuffer = client.getFramebuffer();
        if (framebuffer == null || framebuffer.getColorAttachmentView() == null
                || framebuffer.getDepthAttachmentView() == null) return;
        int frameWidth = framebuffer.textureWidth;
        int frameHeight = framebuffer.textureHeight;
        if (frameWidth <= 0 || frameHeight <= 0) return;

        ensureInitialized();
        ensureTextures(frameWidth, frameHeight);

        viewProj.set(projection).mul(view);
        invViewProj.set(viewProj).invert();

        Vec3d cameraPos = client.gameRenderer.getCamera().getCameraPos();
        float time = (System.currentTimeMillis() % 3600000L) / 1000.0F;
        float reflectivity = MathHelper.clamp(strength, 0.0F, 1.0F);
        float wetness = MathHelper.clamp((wetSurface ? 0.6F : 0.35F) + rain * 0.4F, 0.0F, 1.0F);
        float ripple = MathHelper.clamp((1.0F - roughness) * 0.35F, 0.0F, 1.0F);
        // Sun direction from world time (dimasik: SUN_ANGLE attribute probe, (-sin, cos, 0)).
        float dayFraction = (client.world.getTime() % 24000L) / 24000.0F;
        float sunAngle = (dayFraction - 0.25F) * (float) (Math.PI * 2.0);
        float sunX = -MathHelper.sin(sunAngle);
        float sunY = MathHelper.cos(sunAngle);

        scratch.clear();
        try (MemoryStack stack = MemoryStack.stackPush()) {
            ByteBuffer packed = Std140Builder.onStack(stack, UBO_SIZE)
                    .putMat4f(viewProj)
                    .putMat4f(invViewProj)
                    .putVec4((float) cameraPos.x, (float) cameraPos.y, (float) cameraPos.z, time)
                    .putVec4(0.45F, 0.6F, 0.9F, reflectivity)
                    .putVec4(sunX, sunY, 0.0F, wetness)
                    .putVec4(ripple, 0.45F, 24.0F, 0.35F)
                    .putVec4(24.0F, wetSurface ? 1.0F : 0.0F, 0.0F, 0.0F)
                    .get();
            scratch.put(packed);
        }
        scratch.flip();

        CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
        encoder.copyTextureToTexture(framebuffer.getColorAttachment(), sceneCopy,
                0, 0, 0, 0, 0, frameWidth, frameHeight);
        encoder.writeToBuffer(uniformBuffer.slice(), scratch);

        var linear = RenderSystem.getSamplerCache().get(FilterMode.LINEAR);
        var nearest = RenderSystem.getSamplerCache().get(FilterMode.NEAREST);
        try (RenderPass pass = encoder.createRenderPass(
                () -> "vesence:beautiful_wet_world", framebuffer.getColorAttachmentView(), OptionalInt.empty())) {
            pass.setPipeline(PIPELINE);
            pass.setVertexBuffer(0, dummyVertexBuffer);
            pass.setUniform("WetWorld", uniformBuffer.slice());
            pass.bindTexture("SceneSampler", sceneView, nearest);
            pass.bindTexture("DepthSampler", framebuffer.getDepthAttachmentView(), nearest);
            RenderSystem.bindDefaultUniforms(pass);
            pass.draw(0, 3);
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
                () -> "vesence:beautiful_wet_world_ubo",
                GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, UBO_SIZE);
    }

    private void ensureTextures(int frameWidth, int frameHeight) {
        if (frameWidth == width && frameHeight == height && sceneCopy != null) return;
        closeTextures();
        int usage = GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING;
        sceneCopy = RenderSystem.getDevice().createTexture(
                () -> "vesence:beautiful_wet_world_scene", usage, TextureFormat.RGBA8, frameWidth, frameHeight, 1, 1);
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
