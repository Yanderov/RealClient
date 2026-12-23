package realclient.renderengine.postfx;

import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.textures.TextureFormat;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import realclient.renderengine.render.pipeline.GlassKawaseBlurPipeline;
import realclient.renderengine.render.pipeline.MaskDiffPipeline;
import realclient.renderengine.render.pipeline.ShadowTrailCompositePipeline;
import realclient.renderengine.render.pipeline.TrailAccumPipeline;

public class HandShadowTrailRenderer {
    private static HandShadowTrailRenderer instance;

    private final MinecraftClient client;
    private MaskDiffPipeline maskDiff;
    private GlassKawaseBlurPipeline blurPipeline;
    private TrailAccumPipeline trailAccum;
    private ShadowTrailCompositePipeline composite;

    private GpuTexture sceneBeforeTexture;
    private GpuTextureView sceneBeforeTextureView;
    private GpuTexture sceneAfterTexture;
    private GpuTextureView sceneAfterTextureView;
    private GpuTexture depthBeforeTexture;
    private GpuTextureView depthBeforeTextureView;
    private GpuTexture depthAfterTexture;
    private GpuTextureView depthAfterTextureView;
    private GpuTexture maskTexture;
    private GpuTextureView maskTextureView;

    private GpuTexture trailTextureA;
    private GpuTextureView trailTextureViewA;
    private GpuTexture trailTextureB;
    private GpuTextureView trailTextureViewB;
    private boolean useTrailA = true;

    private int lastWidth = 0;
    private int lastHeight = 0;

    private boolean capturing = false;
    private boolean enabled = false;
    private boolean initialized = false;

    private int shadowColor = 0xFFFF6600;
    private float shadowOpacity = 0.6f;
    private float shadowSoftness = 2.0f;
    private float trailDecay = 0.85f;
    private float trailIntensity = 0.7f;
    private int blurIterations = 2;
    private float itemBlurAmount = 1.0f;
    private float fireHeight = 0.55f;
    private float fireSharpness = 0.45f;
    private float fireInnerFill = 0.35f;
    private float fireThemeStrength = 0.85f;
    private float fireDistortion = 0.0f;
    private float fireLift = 0.0f;
    private float fireWaves = 0.0f;
    private boolean fireAdditive = true;
    private boolean fireDrawHand = true;
    private boolean fireSmearHand = true;

    public HandShadowTrailRenderer() {
        this.client = MinecraftClient.getInstance();
        instance = this;
    }

    public static HandShadowTrailRenderer getInstance() {
        if (instance == null) {
            instance = new HandShadowTrailRenderer();
        }
        return instance;
    }

    private void ensureInitialized() {
        if (initialized) return;

        if (maskDiff != null) maskDiff.close();
        if (blurPipeline != null) blurPipeline.close();
        if (trailAccum != null) trailAccum.close();
        if (composite != null) composite.close();

        this.maskDiff = new MaskDiffPipeline();
        this.blurPipeline = new GlassKawaseBlurPipeline();
        this.trailAccum = new TrailAccumPipeline();
        this.composite = new ShadowTrailCompositePipeline();
        this.lastWidth = 0;
        this.lastHeight = 0;
        this.initialized = true;
    }

    public void setEnabled(boolean enabled) {
        if (this.enabled == enabled) return;
        this.enabled = enabled;
        if (enabled) {
            ensureInitialized();
        } else {
            invalidate();
        }
    }

    public void setShadowColor(int color) { this.shadowColor = color; }
    public void setShadowOpacity(float opacity) { this.shadowOpacity = opacity; }
    public void setShadowSoftness(float softness) { this.shadowSoftness = softness; }
    public void setTrailDecay(float decay) { this.trailDecay = decay; }
    public void setTrailIntensity(float intensity) { this.trailIntensity = intensity; }
    public void setBlurIterations(int iterations) { this.blurIterations = Math.max(1, Math.min(6, iterations)); }
    public void setItemBlurAmount(float amount) { this.itemBlurAmount = amount; }
    public void setFireShape(float height, float sharpness, float innerFill, float themeStrength,
                             float distortion, float lift, float waves) {
        this.fireHeight = height;
        this.fireSharpness = sharpness;
        this.fireInnerFill = innerFill;
        this.fireThemeStrength = themeStrength;
        this.fireDistortion = distortion;
        this.fireLift = lift;
        this.fireWaves = waves;
    }
    public void setFireFlags(boolean additive, boolean drawHand, boolean smearHand) {
        this.fireAdditive = additive;
        this.fireDrawHand = drawHand;
        this.fireSmearHand = smearHand;
    }

    private void ensureTextures(int width, int height) {
        if (width == lastWidth && height == lastHeight && sceneBeforeTexture != null) return;

        cleanupTextures();

        sceneBeforeTexture = createTexture("shadow_trail_scene_before", TextureFormat.RGBA8, width, height);
        sceneBeforeTextureView = RenderSystem.getDevice().createTextureView(sceneBeforeTexture);

        sceneAfterTexture = createTexture("shadow_trail_scene_after", TextureFormat.RGBA8, width, height);
        sceneAfterTextureView = RenderSystem.getDevice().createTextureView(sceneAfterTexture);

        depthBeforeTexture = createTexture("shadow_trail_depth_before", TextureFormat.DEPTH32, width, height);
        depthBeforeTextureView = RenderSystem.getDevice().createTextureView(depthBeforeTexture);

        depthAfterTexture = createTexture("shadow_trail_depth_after", TextureFormat.DEPTH32, width, height);
        depthAfterTextureView = RenderSystem.getDevice().createTextureView(depthAfterTexture);

        maskTexture = createTexture("shadow_trail_mask", TextureFormat.RGBA8, width, height);
        maskTextureView = RenderSystem.getDevice().createTextureView(maskTexture);

        trailTextureA = createTexture("shadow_trail_accum_a", TextureFormat.RGBA8, width, height);
        trailTextureViewA = RenderSystem.getDevice().createTextureView(trailTextureA);

        trailTextureB = createTexture("shadow_trail_accum_b", TextureFormat.RGBA8, width, height);
        trailTextureViewB = RenderSystem.getDevice().createTextureView(trailTextureB);

        lastWidth = width;
        lastHeight = height;
        useTrailA = true;
    }

    private GpuTexture createTexture(String name, TextureFormat format, int width, int height) {
        return RenderSystem.getDevice().createTexture(
            () -> "realclient:" + name,
            GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_COPY_SRC | GpuTexture.USAGE_TEXTURE_BINDING | GpuTexture.USAGE_RENDER_ATTACHMENT,
            format, width, height, 1, 1
        );
    }

    private void cleanupTextures() {
        closeView(sceneBeforeTextureView); sceneBeforeTextureView = null;
        closeTex(sceneBeforeTexture); sceneBeforeTexture = null;
        closeView(sceneAfterTextureView); sceneAfterTextureView = null;
        closeTex(sceneAfterTexture); sceneAfterTexture = null;
        closeView(depthBeforeTextureView); depthBeforeTextureView = null;
        closeTex(depthBeforeTexture); depthBeforeTexture = null;
        closeView(depthAfterTextureView); depthAfterTextureView = null;
        closeTex(depthAfterTexture); depthAfterTexture = null;
        closeView(maskTextureView); maskTextureView = null;
        closeTex(maskTexture); maskTexture = null;
        closeView(trailTextureViewA); trailTextureViewA = null;
        closeTex(trailTextureA); trailTextureA = null;
        closeView(trailTextureViewB); trailTextureViewB = null;
        closeTex(trailTextureB); trailTextureB = null;
    }

    private void closeView(GpuTextureView v) { if (v != null) v.close(); }
    private void closeTex(GpuTexture t) { if (t != null) t.close(); }

    public void captureSceneBefore() {
        if (!enabled) return;
        ensureInitialized();

        Framebuffer fb = client.getFramebuffer();
        if (fb == null || fb.getColorAttachment() == null) return;

        int width = fb.textureWidth;
        int height = fb.textureHeight;
        ensureTextures(width, height);

        CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
        encoder.copyTextureToTexture(fb.getColorAttachment(), sceneBeforeTexture, 0, 0, 0, 0, 0, width, height);

        if (fb.getDepthAttachment() != null) {
            encoder.copyTextureToTexture(fb.getDepthAttachment(), depthBeforeTexture, 0, 0, 0, 0, 0, width, height);
        }

        capturing = true;
    }

    public void captureSceneAfterAndRender() {
        captureSceneAfter();
        render();
    }

    public void captureSceneAfter() {
        if (!enabled || !capturing) return;

        Framebuffer fb = client.getFramebuffer();
        if (fb == null || fb.getColorAttachment() == null) {
            capturing = false;
            return;
        }

        CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
        encoder.copyTextureToTexture(fb.getColorAttachment(), sceneAfterTexture, 0, 0, 0, 0, 0, lastWidth, lastHeight);

        if (fb.getDepthAttachment() != null) {
            encoder.copyTextureToTexture(fb.getDepthAttachment(), depthAfterTexture, 0, 0, 0, 0, 0, lastWidth, lastHeight);
        }

        maskDiff.createMask(
            maskTextureView,
            sceneBeforeTextureView,
            sceneAfterTextureView,
            depthBeforeTextureView,
            depthAfterTextureView,
            lastWidth,
            lastHeight
        );

        GpuTextureView prevTrailView = useTrailA ? trailTextureViewA : trailTextureViewB;
        GpuTextureView nextTrailView = useTrailA ? trailTextureViewB : trailTextureViewA;

        trailAccum.accumulate(
            nextTrailView,
            prevTrailView,
            maskTextureView,
            trailDecay
        );

        useTrailA = !useTrailA;
    }

    public void render() {
        if (!enabled || !capturing) return;

        Framebuffer fb = client.getFramebuffer();
        if (fb == null || fb.getColorAttachment() == null) {
            capturing = false;
            return;
        }

        GpuTextureView currentTrailView = useTrailA ? trailTextureViewA : trailTextureViewB;
        GpuTexture currentTrailTex = useTrailA ? trailTextureA : trailTextureB;

        GpuTextureView blurredTrail = blurPipeline.blur(
            currentTrailTex,
            currentTrailView,
            lastWidth,
            lastHeight,
            blurIterations,
            shadowSoftness
        );

        if (blurredTrail == null) {
            capturing = false;
            return;
        }

        composite.composite(
            fb.getColorAttachmentView(),
            sceneAfterTextureView,
            maskTextureView,
            blurredTrail,
            sceneAfterTextureView,
            lastWidth,
            lastHeight,
            shadowColor,
            shadowOpacity,
            shadowSoftness,
            trailIntensity,
            itemBlurAmount,
            fireHeight, fireSharpness, fireInnerFill, fireThemeStrength,
            fireDistortion, fireLift, fireWaves, fireAdditive, fireDrawHand, fireSmearHand
        );

        capturing = false;
    }

    public void invalidate() {
        cleanupTextures();
        if (maskDiff != null) { maskDiff.close(); maskDiff = null; }
        if (blurPipeline != null) { blurPipeline.close(); blurPipeline = null; }
        if (trailAccum != null) { trailAccum.close(); trailAccum = null; }
        if (composite != null) { composite.close(); composite = null; }
        lastWidth = 0;
        lastHeight = 0;
        initialized = false;
        capturing = false;
        enabled = false;
    }
}
