package realclient.module.impl.visuals;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuFence;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.nio.ByteBuffer;
import java.util.Optional;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gl.UniformType;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Quaterniond;
import org.joml.Vector3d;
import org.joml.Vector3dc;
import org.lwjgl.system.MemoryStack;
import realclient.event.EventInit;
import realclient.event.render.EventRender3D;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.Setting;
import realclient.module.api.setting.impl.SliderSetting;

@IModule(name = "MotionBlur", description = "Физически основанный MotionBlur, очень сильно повышает плавность картинки.", category = Category.VISUALS, bind = -1)
@Environment(EnvType.CLIENT)
public class MotionBlur extends Module {
    private static final org.slf4j.Logger LOGGER = org.slf4j.LoggerFactory.getLogger(MotionBlur.class);
    private static final float SMOOTHNESS_DEFAULT = 0.68F;

    private static final RenderPipeline PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.TRANSFORMS_AND_PROJECTION_SNIPPET)
                    .withLocation(Identifier.of("realclient", "pipeline/motion_blur"))
                    .withVertexShader(Identifier.of("realclient", "core/hands_fullscreen"))
                    .withFragmentShader(Identifier.of("realclient", "core/motion_blur"))
                    .withVertexFormat(VertexFormats.EMPTY, VertexFormat.DrawMode.TRIANGLES)
                    .withUniform("MotionBlur", UniformType.UNIFORM_BUFFER)
                    .withSampler("SceneSampler")
                    .withSampler("DepthSampler")
                    .withCull(false)
                    .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
                    .withDepthWrite(false)
                    .withBlend(BlendFunction.TRANSLUCENT)
                    .build());

    private final SliderSetting smoothness;
    private final Matrix4f matrix = new Matrix4f();
    private final Matrix4f matrix4f = new Matrix4f();
    private final Matrix4f currentMatrix = new Matrix4f();
    private final Matrix4f lastMatrix = new Matrix4f();
    private final Matrix4f nextMatrix = new Matrix4f();
    private final Matrix4f prevMatrix = new Matrix4f();
    private final MotionBlurState history = new MotionBlurState();
    private final GpuBuffer[] gpuBuffers = new GpuBuffer[3];
    private final GpuFence[] gpuFences = new GpuFence[gpuBuffers.length];
    private GpuTexture outputTexture;
    private GpuTextureView outputView;
    private GpuBuffer dummyVertex;
    private int bufferIndex;
    private int lastWidth;
    private int lastHeight;
    private boolean failed;
    private Vec3d lastPos = Vec3d.ZERO;
    private float lastYaw;
    private float lastPitch;
    private Object lastPerspective;

    public MotionBlur() {
        smoothness = new SliderSetting("Smoothness", SMOOTHNESS_DEFAULT, 0.0, 1.0, 0.01);
        addSettings(new Setting[]{smoothness});
    }

    @Override
    public void onDisable() {
        cleanup();
        super.onDisable();
    }

    private void cleanup() {
        failed = false;
        bufferIndex = 0;
        resetHistory();
        for (int i = 0; i < gpuBuffers.length; i++) {
            if (gpuFences[i] != null) {
                try { gpuFences[i].close(); } catch (Throwable ignored) {}
                gpuFences[i] = null;
            }
            GpuBuffer buffer = gpuBuffers[i];
            gpuBuffers[i] = null;
            if (buffer != null && !buffer.isClosed()) {
                try { buffer.close(); } catch (Throwable ignored) {}
            }
        }
        destroyOutput();
    }

    private void destroyOutput() {
        if (outputView != null && !outputView.isClosed()) outputView.close();
        if (outputTexture != null && !outputTexture.isClosed()) outputTexture.close();
        if (dummyVertex != null && !dummyVertex.isClosed()) dummyVertex.close();
        outputView = null;
        outputTexture = null;
        dummyVertex = null;
    }

    private void resetHistory() {
        history.update();
        lastPerspective = null;
        lastPos = Vec3d.ZERO;
        lastYaw = 0.0F;
        lastPitch = 0.0F;
        currentMatrix.identity();
        lastMatrix.identity();
    }

    private static float clampDelta(float value) {
        return !Float.isFinite(value) ? 0.0F : MathHelper.clamp(value, -0.24F, 0.24F);
    }

    private StrengthEntry computeStrength() {
        float delta = MathHelper.clamp(smoothness.get().floatValue(), 0.0F, 1.0F);
        float alpha = delta * delta * (3.0F - 2.0F * delta);
        return new StrengthEntry(
                0.38F + alpha * 0.92F,
                1.1F + alpha * 2.25F,
                5 + Math.round(alpha * 7.0F),
                24.0F + alpha * 82.0F,
                0.3F + alpha * 0.42F,
                0.22F + alpha * 1.12F,
                0.68F,
                2.85F - alpha * 1.35F,
                0.035F + (1.0F - alpha) * 0.075F);
    }

    private int measure() {
        int slot = bufferIndex % gpuBuffers.length;
        if (gpuFences[slot] != null) {
            try { gpuFences[slot].close(); } catch (Throwable ignored) {}
            gpuFences[slot] = null;
        }
        return slot;
    }

    private float computeCameraDelta(Camera camera) {
        float yawDelta = MathHelper.wrapDegrees(camera.getYaw() - lastYaw);
        float pitchDelta = camera.getPitch() - lastPitch;
        double moved = camera.getCameraPos().distanceTo(lastPos);
        float rotational = Math.abs(yawDelta) * 0.00175F + Math.abs(pitchDelta) * 0.00225F;
        float translational = (float) Math.min(0.12, moved * 0.045);
        return rotational + translational;
    }

    @EventInit
    public void onRender3D(EventRender3D event) {
        createMatrix(event);
    }

    private void createMatrix(EventRender3D event) {
        if (failed || !enable || mc.world == null || mc.player == null || mc.currentScreen != null) {
            resetHistory();
            return;
        }
        matrix.set(event.getProjectionMatrix());
        matrix4f.set(event.getMatrixStack().peek().getPositionMatrix());
        if (!matrix.isFinite() || !matrix4f.isFinite()) {
            resetHistory();
            return;
        }
        Camera camera = mc.gameRenderer.getCamera();
        Framebuffer fb = mc.getFramebuffer();
        if (fb == null || camera == null) {
            resetHistory();
            return;
        }
        GpuTexture color = fb.getColorAttachment();
        GpuTextureView colorView = fb.getColorAttachmentView();
        GpuTexture depth = fb.getDepthAttachment();
        GpuTextureView depthView = fb.getDepthAttachmentView();
        if (color == null || color.isClosed() || colorView == null || colorView.isClosed()
                || depth == null || depth.isClosed() || depthView == null || depthView.isClosed()) {
            resetHistory();
            return;
        }
        int width = color.getWidth(0);
        int height = color.getHeight(0);
        if (width <= 1 || height <= 1 || fb.textureWidth != width || fb.textureHeight != height
                || depth.getWidth(0) != width || depth.getHeight(0) != height) {
            resetHistory();
            return;
        }
        StrengthEntry strength = computeStrength();
        if (strength.strength() <= 1.0E-5F) {
            resetHistory();
            return;
        }
        if (lastWidth != width || lastHeight != height) {
            resetHistory();
            lastWidth = width;
            lastHeight = height;
        }
        if (Math.abs(matrix.determinant()) <= 1.0E-8F || Math.abs(matrix4f.determinant()) <= 1.0E-8F) {
            resetHistory();
            return;
        }
        Object perspective = mc.options.getPerspective();
        if (lastPerspective != perspective) resetHistory();
        lastPerspective = perspective;
        Vec3d camPos = camera.getCameraPos();
        if (!history.isTimeValid(System.nanoTime(), matrix, matrix4f, camPos.x, camPos.y, camPos.z, camera.getYaw(), camera.getPitch())) {
            return;
        }
        currentMatrix.set(history.renderMatrix());
        lastMatrix.set(history.getMatrix());
        lastPos = new Vec3d(history.renderPos().x(), history.renderPos().y(), history.renderPos().z());
        lastYaw = history.renderYaw();
        lastPitch = history.calculate();
        float delta = computeCameraDelta(camera);
        float yawOffset = clampDelta(MathHelper.wrapDegrees(camera.getYaw() - lastYaw) * 0.0062F);
        float pitchOffset = clampDelta((camera.getPitch() - lastPitch) * -0.0074F);
        if (delta < strength.activation() * 2.5E-4F) return;
        nextMatrix.set(matrix).invert();
        prevMatrix.set(matrix4f).invert();
        if (!nextMatrix.isFinite() || !prevMatrix.isFinite() || !currentMatrix.isFinite() || !lastMatrix.isFinite()) {
            resetHistory();
            return;
        }
        Vec3d camDelta = camPos.subtract(lastPos);
        try (MemoryStack stack = MemoryStack.stackPush()) {
            int slot = measure();
            ensureOutput(width, height, color);
            if (outputTexture == null || outputView == null) throw new IllegalStateException("MotionBlur output unavailable");
            CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
            ByteBuffer buffer = Std140Builder.onStack(stack, 336)
                    .putMat4f(nextMatrix)
                    .putMat4f(prevMatrix)
                    .putMat4f(currentMatrix)
                    .putMat4f(lastMatrix)
                    .putVec4((float) camDelta.x, (float) camDelta.y, (float) camDelta.z, strength.strength())
                    .putVec4(strength.temporalScale(), 0.0F, 0.0F, 0.0F)
                    .putVec4(strength.maxRadius(), strength.edgeFocus(), strength.chromatic(), strength.depthGuard())
                    .putVec4(strength.decay(), strength.activation(), delta, strength.samples())
                    .putVec4(yawOffset, pitchOffset, width, height)
                    .get();
            GpuBuffer gpuBuffer = gpuBuffers[slot];
            if (gpuBuffer == null || gpuBuffer.isClosed()) {
                gpuBuffer = RenderSystem.getDevice().createBuffer(() -> "MotionBlur uniforms", GpuBuffer.USAGE_UNIFORM, 336L);
                gpuBuffers[slot] = gpuBuffer;
            }
            encoder.writeToBuffer(gpuBuffer.slice(), buffer);
            try (RenderPass pass = encoder.createRenderPass(() -> "MotionBlur", outputView, java.util.OptionalInt.empty())) {
                pass.setPipeline(PIPELINE);
                pass.setVertexBuffer(0, dummyVertex);
                pass.bindTexture("SceneSampler", colorView, RenderSystem.getSamplerCache().get(FilterMode.LINEAR));
                pass.bindTexture("DepthSampler", depthView, RenderSystem.getSamplerCache().get(FilterMode.NEAREST));
                pass.setUniform("MotionBlur", gpuBuffer.slice());
                pass.draw(0, 6);
            }
            encoder.copyTextureToTexture(outputTexture, color, 0, 0, 0, 0, 0, width, height);
            gpuFences[slot] = encoder.createFence();
            bufferIndex = (slot + 1) % gpuBuffers.length;
        } catch (Throwable ex) {
            if (!failed) {
                failed = true;
                LOGGER.error("MotionBlur apply failed", ex);
            }
            resetHistory();
        }
    }

    private void ensureOutput(int width, int height, GpuTexture source) {
        if (outputTexture != null && outputView != null && !outputTexture.isClosed() && !outputView.isClosed()
                && outputTexture.getWidth(0) == width && outputTexture.getHeight(0) == height) {
            return;
        }
        destroyOutput();
        outputTexture = RenderSystem.getDevice().createTexture(
                () -> "MotionBlur output", GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_COPY_SRC
                        | GpuTexture.USAGE_TEXTURE_BINDING | GpuTexture.USAGE_RENDER_ATTACHMENT,
                source.getFormat(), width, height, 1, 1);
        outputView = RenderSystem.getDevice().createTextureView(outputTexture);
        ByteBuffer dummy = ByteBuffer.allocateDirect(4);
        dummy.putInt(0);
        dummy.flip();
        dummyVertex = RenderSystem.getDevice().createBuffer(() -> "motion_blur dummy", GpuBuffer.USAGE_VERTEX, dummy);
    }

    private record StrengthEntry(float strength, float temporalScale, int samples, float maxRadius,
                                 float edgeFocus, float chromatic, float depthGuard, float decay, float activation) {
    }

    private static final class MotionBlurState {
        private static final long TIMESTAMP = 16666666L;
        private final RenderState[] ring = new RenderState[128];
        private final RenderState current = new RenderState();
        private final Matrix4f matrix = new Matrix4f();
        private int head;
        private int size;

        private RenderState at(int index) {
            return ring[(head + index) % 128];
        }

        private float renderYaw() {
            return current.yaw;
        }

        private Vector3dc renderPos() {
            return current.pos;
        }

        private boolean isTimeValid(long time, Matrix4fc proj, Matrix4fc view, double x, double y, double z, float yaw, float pitch) {
            if (!proj.isFinite() || !view.isFinite() || !Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)
                    || !Float.isFinite(yaw) || !Float.isFinite(pitch)) {
                update();
                return false;
            }
            if (size > 0) {
                RenderState prev = at(size - 1);
                if (time <= prev.timestamp || time - prev.timestamp > 250000000L || prev.pos.distanceSquared(x, y, z) > 64.0) {
                    update();
                }
            }
            int slotIndex = (head + size) % 128;
            RenderState next = ring[slotIndex];
            if (next == null) ring[slotIndex] = next = new RenderState();
            next.timestamp = time;
            next.matrix.set(proj);
            view.getNormalizedRotation(next.quat);
            next.pos.set(x, y, z);
            next.yaw = yaw;
            next.pitch = pitch;
            if (size == 128) {
                head = (head + 1) % 128;
            } else {
                size++;
            }
            if (size < 2) return false;
            long target = time - TIMESTAMP;
            while (size > 2 && at(1).timestamp <= target) {
                head = (head + 1) % 128;
                size--;
            }
            RenderState a = at(0);
            RenderState b = at(1);
            double factor = MathHelper.clamp((double) (target - a.timestamp) / (double) (b.timestamp - a.timestamp), 0.0, 1.0);
            a.matrix.lerp(b.matrix, (float) factor, current.matrix);
            a.quat.slerp(b.quat, factor, current.quat).normalize();
            current.quat.get(matrix);
            a.pos.lerp(b.pos, factor, current.pos);
            float yawDelta = b.yaw - a.yaw;
            yawDelta -= (float) Math.floor((yawDelta + 180.0F) / 360.0F) * 360.0F;
            current.yaw = a.yaw + yawDelta * (float) factor;
            current.pitch = a.pitch + (b.pitch - a.pitch) * (float) factor;
            return true;
        }

        private Matrix4fc getMatrix() {
            return matrix;
        }

        private Matrix4fc renderMatrix() {
            return current.matrix;
        }

        private void update() {
            head = 0;
            size = 0;
        }

        private float calculate() {
            return current.pitch;
        }

        private static final class RenderState {
            private long timestamp;
            private final Matrix4f matrix = new Matrix4f();
            private final Quaterniond quat = new Quaterniond();
            private final Vector3d pos = new Vector3d();
            private float yaw;
            private float pitch;
        }
    }
}