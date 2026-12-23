package realclient.renderengine.postfx;

import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTextureView;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import realclient.renderengine.render.pipeline.RelevantHandFirePipeline;

public final class RelevantHandFireRenderer {
    private static RelevantHandFireRenderer instance;

    private final MinecraftClient client = MinecraftClient.getInstance();
    private final HandShaderContext context = new HandShaderContext();
    private RelevantHandFirePipeline pipeline;
    private boolean enabled;

    private float themeR = 1.0f;
    private float themeG = 0.58f;
    private float themeB = 0.68f;
    private boolean tintFromItem;
    private float brightness = 1.0f;
    private float persistence = 0.98f;
    private float animationSpeed = 1.0f;
    private float blur = 28.0f;
    private float height = 0.55f;
    private float sharpness = 0.45f;
    private float smearStrength = 0.65f;
    private float innerFill = 0.35f;
    private float themeStrength = 0.85f;
    private float distortion;
    private float lift;
    private float waves;
    private float opacity = 1.0f;
    private boolean additive = true;
    private boolean drawHand = true;
    private boolean smearHand = true;
    private final long startTimeNanos = System.nanoTime();

    public static RelevantHandFireRenderer getInstance() {
        if (instance == null) instance = new RelevantHandFireRenderer();
        return instance;
    }

    public void setEnabled(boolean enabled) {
        if (this.enabled == enabled) return;
        this.enabled = enabled;
        if (enabled) {
            ensurePipeline();
        } else {
            context.close();
            if (pipeline != null) {
                pipeline.close();
                pipeline = null;
            }
        }
    }

    public void captureBeforeHands() {
        if (!enabled) return;
        ensurePipeline();
        context.captureBefore();
    }

    public void captureAfterHands() {
        if (!enabled) return;
        ensurePipeline();
        context.captureAfter();
    }

    public boolean render() {
        if (!enabled || !context.isAfterCaptured()) return false;
        ensurePipeline();
        try {
            Framebuffer framebuffer = client.getFramebuffer();
            if (framebuffer == null || framebuffer.getColorAttachment() == null) return false;

            int width = context.width();
            int height = context.height();
            pipeline.createMask(context.mask(), context.depthBefore(), context.depthAfter(), width, height);

            float time = (System.nanoTime() - startTimeNanos) / 1_000_000_000.0f * animationSpeed;
            GpuTextureView trail = pipeline.update(
                context.mask(), context.sceneAfter(), width, height,
                time, themeR, themeG, themeB,
                brightness, opacity, distortion, lift, waves,
                themeStrength, tintFromItem, persistence, this.height
            );
            if (trail == null) return false;

            GpuTextureView blurred = pipeline.blur(trail, width, height, blur);
            if (blurred == null) blurred = trail;

            if (!drawHand) {
                CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
                encoder.copyTextureToTexture(
                    context.sceneBefore().texture(), framebuffer.getColorAttachment(),
                    0, 0, 0, 0, 0, width, height
                );
            }

            pipeline.composite(
                framebuffer.getColorAttachmentView(), trail, blurred, context.mask(),
                time, themeR, themeG, themeB,
                opacity, brightness, lift, waves, distortion,
                smearHand, tintFromItem, this.height, sharpness,
                smearStrength, innerFill, themeStrength, additive
            );
            return true;
        } finally {
            context.endFrame();
        }
    }

    public boolean renderShared(
        GpuTextureView target, GpuTextureView sceneBefore, GpuTextureView sceneAfter,
        GpuTextureView handMask, int width, int height
    ) {
        if (!enabled || target == null || sceneBefore == null || sceneAfter == null
                || handMask == null || width <= 0 || height <= 0) return false;
        ensurePipeline();

        float time = (System.nanoTime() - startTimeNanos) / 1_000_000_000.0f * animationSpeed;
        GpuTextureView trail = pipeline.update(
            handMask, sceneAfter, width, height,
            time, themeR, themeG, themeB,
            brightness, opacity, distortion, lift, waves,
            themeStrength, tintFromItem, persistence, this.height
        );
        if (trail == null) return false;

        GpuTextureView blurred = pipeline.blur(trail, width, height, blur);
        if (blurred == null) blurred = trail;

        if (!drawHand) {
            CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
            encoder.copyTextureToTexture(
                sceneBefore.texture(), target.texture(),
                0, 0, 0, 0, 0, width, height
            );
        }

        pipeline.composite(
            target, trail, blurred, handMask,
            time, themeR, themeG, themeB,
            opacity, brightness, lift, waves, distortion,
            smearHand, tintFromItem, this.height, sharpness,
            smearStrength, innerFill, themeStrength, additive
        );
        return true;
    }

    public void invalidate() {
        context.close();
        if (pipeline != null) {
            pipeline.close();
            pipeline = null;
        }
        enabled = false;
    }

    private void ensurePipeline() {
        if (pipeline == null) pipeline = new RelevantHandFirePipeline();
    }

    public void setThemeColor(int color) {
        themeR = ((color >>> 16) & 0xFF) / 255.0f;
        themeG = ((color >>> 8) & 0xFF) / 255.0f;
        themeB = (color & 0xFF) / 255.0f;
    }

    public void setTintFromItem(boolean value) { tintFromItem = value; }
    public void setBrightness(float value) { brightness = value; }
    public void setPersistence(float value) { persistence = value; }
    public void setAnimationSpeed(float value) { animationSpeed = Math.max(0.05f, Math.min(5.0f, value)); }
    public void setBlur(float value) { blur = value; }
    public void setHeight(float value) { height = value; }
    public void setSharpness(float value) { sharpness = value; }
    public void setSmearStrength(float value) { smearStrength = value; }
    public void setInnerFill(float value) { innerFill = value; }
    public void setThemeStrength(float value) { themeStrength = value; }
    public void setDistortion(float value) { distortion = value; }
    public void setLift(float value) { lift = value; }
    public void setWaves(float value) { waves = value; }
    public void setOpacity(float value) { opacity = value; }
    public void setAdditive(boolean value) { additive = value; }
    public void setDrawHand(boolean value) { drawHand = value; }
    public void setSmearHand(boolean value) { smearHand = value; }
}
