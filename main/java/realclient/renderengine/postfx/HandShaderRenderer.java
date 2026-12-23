package realclient.renderengine.postfx;

import com.mojang.blaze3d.textures.GpuTextureView;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import realclient.renderengine.render.pipeline.HandFirePipeline;
import realclient.renderengine.render.pipeline.HandInfluencePipeline;
import realclient.renderengine.render.pipeline.HandKawaseBlurPipeline;
import realclient.renderengine.render.pipeline.HandMaskDiffPipeline;
import realclient.renderengine.render.pipeline.HandTrailPipeline;

public final class HandShaderRenderer {
    private static HandShaderRenderer instance;

    private final MinecraftClient client = MinecraftClient.getInstance();
    private final HandShaderContext context = new HandShaderContext();
    private HandFirePipeline firePipeline;
    private HandTrailPipeline handTrail;
    private HandInfluencePipeline influencePipeline;
    private HandKawaseBlurPipeline kawaseBlur;
    private HandMaskDiffPipeline maskDiff;

    private boolean initialized;
    private boolean enabled;
    private float intensity = 1.0f;
    private float radius = 8.0f;
    private float speed = 1.0f;
    private float flameHeight = 1.0f;
    private float trailBlurRadius = 1.55f;
    private float trailSoftness = 1.35f;
    private float trailFade = 0.84f;
    private float handBlurRadius = 1.45f;
    private float handSoftness = 1.25f;
    private float handFade = 0.68f;
    private float smoke = 0.55f;
    private float colorR = 0.6f;
    private float colorG = 0.2f;
    private float colorB = 1.0f;
    private float colorA = 1.0f;
    private float attackImpulse;
    private float slashImpulse;
    private float slashDirection = 1.0f;
    private long startTimeNanos = System.nanoTime();

    public static HandShaderRenderer getInstance() {
        if (instance == null) instance = new HandShaderRenderer();
        return instance;
    }

    public void setEnabled(boolean enabled) {
        if (this.enabled == enabled) return;
        this.enabled = enabled;
        if (enabled) {
            ensureInitialized();
        } else {
            attackImpulse = 0.0f;
            slashImpulse = 0.0f;
            context.close();
            closePipelines();
            initialized = false;
        }
    }

    public boolean isEnabled() { return enabled; }
    public void setIntensity(float value) { intensity = value; }
    public void setRadius(float value) { radius = value; }
    public void setBlurRadius(float value) { trailBlurRadius = value; handBlurRadius = value; }
    public void setSpeed(float value) { speed = value; }
    public void setFlameHeight(float value) { flameHeight = value; }
    public void setTrailBlurRadius(float value) { trailBlurRadius = value; }
    public void setHandBlurRadius(float value) { handBlurRadius = value; }
    public void setTrailSoftness(float value) { trailSoftness = value; }
    public void setHandSoftness(float value) { handSoftness = value; }
    public void setSoftness(float value) { trailSoftness = value; handSoftness = value; }
    public void setTrailFade(float value) { trailFade = value; }
    public void setHandFade(float value) { handFade = value; }
    public void setSmoke(float value) { smoke = value; }

    public void setColor(float red, float green, float blue, float alpha) {
        colorR = red;
        colorG = green;
        colorB = blue;
        colorA = alpha;
    }

    public void pulseAttack() {
        attackImpulse = 1.0f;
        slashImpulse = 1.0f;
        slashDirection = -slashDirection;
    }

    public void captureSceneBeforeHands() {
        if (!enabled) return;
        ensureInitialized();
        context.captureBefore();
    }

    public void captureSceneAfterHands() {
        if (!enabled) return;
        ensureInitialized();
        context.captureAfter();
    }

    public boolean renderFireEffect() {
        if (!enabled || !context.isAfterCaptured()) return false;
        ensureInitialized();

        try {
            Framebuffer framebuffer = client.getFramebuffer();
            if (framebuffer == null || framebuffer.getColorAttachment() == null) return false;

            return renderFireEffectInternal(
                framebuffer.getColorAttachmentView(),
                context.sceneBefore(), context.sceneAfter(),
                context.depthBefore(), context.depthAfter(), context.mask(),
                context.width(), context.height(), false
            );
        } finally {
            context.endFrame();
        }
    }

    public boolean renderFireEffectShared(
        GpuTextureView target,
        GpuTextureView sceneAfter,
        GpuTextureView mask,
        int width,
        int height
    ) {
        if (!enabled || target == null || sceneAfter == null || mask == null
                || width <= 0 || height <= 0) {
            return false;
        }
        ensureInitialized();
        return renderFireEffectInternal(
            target, null, sceneAfter, null, null,
            mask, width, height, true
        );
    }

    private boolean renderFireEffectInternal(
        GpuTextureView target,
        GpuTextureView sceneBefore,
        GpuTextureView sceneAfter,
        GpuTextureView depthBefore,
        GpuTextureView depthAfter,
        GpuTextureView mask,
        int width,
        int height,
        boolean maskPrepared
    ) {
        if (!maskPrepared) {
            maskDiff.createMask(mask, sceneBefore, sceneAfter, depthBefore, depthAfter, width, height);
        }

        float time = (System.nanoTime() - startTimeNanos) / 1_000_000_000.0f;
        float swing = 0.0f;
        if (client.player != null && client.player.handSwinging) {
            swing = 1.0f - Math.min(1.0f, client.player.handSwingProgress);
        }

        float activity = Math.max(attackImpulse, swing);
        float slash = slashImpulse;
        attackImpulse *= handFade;
        slashImpulse *= trailFade;
        if (attackImpulse < 0.01f) attackImpulse = 0.0f;
        if (slashImpulse < 0.01f) slashImpulse = 0.0f;

        GpuTextureView influenceView = influencePipeline.build(
            mask, handTrail.currentView(width, height), width, height
        );
        if (influenceView == null) return false;

        GpuTextureView trailView = handTrail.update(
            sceneAfter, mask, influenceView, width, height,
            time, intensity, colorR, colorG, colorB, colorA,
            radius, speed, flameHeight, trailSoftness, trailBlurRadius,
            smoke, activity, slash, slashDirection, trailFade
        );
        if (trailView == null) return false;

        int blurIterations = handBlurRadius >= 2.15f ? 3 : handBlurRadius >= 1.05f ? 2 : 1;
        GpuTextureView smokeView = kawaseBlur.blur(
            handTrail.texture(), trailView, width, height,
            blurIterations, Math.max(1.05f, handBlurRadius * 1.22f)
        );
        if (smokeView == null) smokeView = trailView;

        firePipeline.composite(
            target, smokeView, mask, influenceView,
            width, height, time, intensity, colorR, colorG, colorB, colorA,
            radius, speed, flameHeight, handSoftness, handBlurRadius, smoke, activity
        );
        return true;
    }

    public void invalidate() {
        closePipelines();
        context.close();
        initialized = false;
        enabled = false;
    }

    public void close() {
        invalidate();
    }

    private void ensureInitialized() {
        if (initialized) return;
        closePipelines();
        firePipeline = new HandFirePipeline();
        handTrail = new HandTrailPipeline();
        influencePipeline = new HandInfluencePipeline();
        kawaseBlur = new HandKawaseBlurPipeline();
        maskDiff = new HandMaskDiffPipeline();
        startTimeNanos = System.nanoTime();
        initialized = true;
    }

    private void closePipelines() {
        if (firePipeline != null) { firePipeline.close(); firePipeline = null; }
        if (handTrail != null) { handTrail.close(); handTrail = null; }
        if (influencePipeline != null) { influencePipeline.close(); influencePipeline = null; }
        if (kawaseBlur != null) { kawaseBlur.close(); kawaseBlur = null; }
        if (maskDiff != null) { maskDiff.close(); maskDiff = null; }
    }
}
