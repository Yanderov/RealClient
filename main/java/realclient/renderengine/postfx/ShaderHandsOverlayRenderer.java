package realclient.renderengine.postfx;

import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.textures.TextureFormat;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import realclient.renderengine.render.pipeline.GlassKawaseBlurPipeline;
import realclient.renderengine.render.pipeline.HandsOverlayPipeline;
import realclient.renderengine.render.pipeline.MaskDiffPipeline;
import realclient.renderengine.render.pipeline.BlockHighlightHandsPipeline;

public final class ShaderHandsOverlayRenderer {
    private static ShaderHandsOverlayRenderer instance;
    private final MinecraftClient client = MinecraftClient.getInstance();
    private MaskDiffPipeline maskDiff;
    private GlassKawaseBlurPipeline blur;
    private HandsOverlayPipeline overlay;
    private BlockHighlightHandsPipeline blockHighlightHands;
    private GpuTexture before, after, depthBefore, depthAfter, mask;
    private GpuTextureView beforeView, afterView, depthBeforeView, depthAfterView, maskView;
    private int width, height;
    private boolean capturing;
    private boolean maskReady;

    public static ShaderHandsOverlayRenderer getInstance() {
        if (instance == null) instance = new ShaderHandsOverlayRenderer();
        return instance;
    }

    public void captureBefore() {
        Framebuffer framebuffer = client.getFramebuffer();
        if (framebuffer == null || framebuffer.getColorAttachment() == null) return;
        ensure(framebuffer.textureWidth, framebuffer.textureHeight);
        CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
        encoder.copyTextureToTexture(framebuffer.getColorAttachment(), before, 0, 0, 0, 0, 0, width, height);
        if (framebuffer.getDepthAttachment() != null)
            encoder.copyTextureToTexture(framebuffer.getDepthAttachment(), depthBefore, 0, 0, 0, 0, 0, width, height);
        capturing = true;
        maskReady = false;
    }

    public void captureAfter() {
        if (!capturing) return;
        Framebuffer framebuffer = client.getFramebuffer();
        if (framebuffer == null || framebuffer.getColorAttachment() == null) { capturing = false; return; }
        CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
        encoder.copyTextureToTexture(framebuffer.getColorAttachment(), after, 0, 0, 0, 0, 0, width, height);
        if (framebuffer.getDepthAttachment() != null)
            encoder.copyTextureToTexture(framebuffer.getDepthAttachment(), depthAfter, 0, 0, 0, 0, 0, width, height);
    }

    public void renderStatic(int[] palette, float opacity) {
        render(palette, 0, opacity, false, 0.0F, false, 0.0F, 0.0F);
    }

    public void renderSilentEffect(int color, int effect, float opacity, float thickness,
                                   float strength, float time, float glowRadius) {
        if (!prepareComposite()) return;
        Framebuffer framebuffer = client.getFramebuffer();
        if (framebuffer == null || framebuffer.getColorAttachment() == null) return;

        GpuTextureView blurView = maskView;
        float tapScale = Math.max(0.5F, glowRadius / 12.0F);
        if (effect == 4) {
            if (blur == null) blur = new GlassKawaseBlurPipeline();
            int iterations = Math.max(1, Math.min(4, (int) Math.ceil(glowRadius / 16.0F)));
            blurView = blur.blur(mask, maskView, width, height, iterations,
                    Math.max(0.5F, glowRadius / 18.0F));
            if (blurView == null) return;
        }

        if (overlay == null) overlay = new HandsOverlayPipeline();
        overlay.renderSilent(framebuffer.getColorAttachmentView(), maskView, blurView,
                width, height, color, effect, opacity, thickness, strength, time, tapScale);
    }

    public void renderWave(int[] palette, float opacity) {
        renderWave(palette, opacity, 1.0F);
    }

    public void renderWave(int[] palette, float opacity, float speed) {
        render(palette, 1, opacity, false, 0.0F, false, 0.0F, speed);
    }

    public void renderOutline(int[] palette, boolean outlineEnabled, float outlineWidth,
                              boolean glowEnabled, float glowStrength, boolean animated, float animationSpeed) {
        renderOutline(palette, outlineEnabled, outlineWidth, glowEnabled, glowStrength,
            animated, animationSpeed, 2.0F);
    }

    public void renderOutline(int[] palette, boolean outlineEnabled, float outlineWidth,
                              boolean glowEnabled, float glowStrength, boolean animated,
                              float animationSpeed, float glowRadius) {
        render(palette, 2, 1.0F, outlineEnabled, outlineWidth, glowEnabled,
            glowStrength, animated ? animationSpeed : 0.0F, glowRadius);
    }

    public void renderBlockHighlightHands(
        String mode, float alpha, int[] themePalette,
        float speed, float scale, float brightness, float saturation,
        float contrast, float distortion, float detail, float themeStrength,
        float edgeSoftness, float edgeGlowStrength, float pulse, boolean useTheme
    ) {
        if (!prepareComposite()) return;
        Framebuffer framebuffer = client.getFramebuffer();
        if (framebuffer == null || framebuffer.getColorAttachment() == null) {
            return;
        }
        if (blockHighlightHands == null) blockHighlightHands = new BlockHighlightHandsPipeline();
        blockHighlightHands.render(
            framebuffer.getColorAttachmentView(), maskView, width, height,
            mode, alpha, themePalette,
            speed, scale, brightness, saturation,
            contrast, distortion, detail, themeStrength,
            edgeSoftness, edgeGlowStrength, pulse, useTheme
        );
    }

    public void renderRelevantFire(RelevantHandFireRenderer renderer) {
        if (renderer == null || !prepareComposite()) return;
        Framebuffer framebuffer = client.getFramebuffer();
        if (framebuffer == null || framebuffer.getColorAttachment() == null) {
            return;
        }
        renderer.renderShared(
            framebuffer.getColorAttachmentView(), beforeView, afterView,
            maskView, width, height
        );
    }

    public void renderHandShader(HandShaderRenderer renderer) {
        if (renderer == null || !prepareComposite() || afterView == null) return;
        Framebuffer framebuffer = client.getFramebuffer();
        if (framebuffer == null || framebuffer.getColorAttachment() == null) return;
        renderer.renderFireEffectShared(
            framebuffer.getColorAttachmentView(),
            afterView, maskView,
            width, height
        );
    }

    private void render(int[] palette, int mode, float opacity, boolean outlineEnabled, float outlineWidth,
                        boolean glowEnabled, float glowStrength, float animationSpeed) {
        render(palette, mode, opacity, outlineEnabled, outlineWidth, glowEnabled, glowStrength, animationSpeed, 2.0F);
    }

    private void render(int[] palette, int mode, float opacity, boolean outlineEnabled, float outlineWidth,
                        boolean glowEnabled, float glowStrength, float animationSpeed, float glowRadius) {
        if (!prepareComposite()) return;
        Framebuffer framebuffer = client.getFramebuffer();
        if (framebuffer == null || framebuffer.getColorAttachment() == null) return;
        if (overlay == null) overlay = new HandsOverlayPipeline();

        GpuTextureView blurred;
        if (mode == 0) {
            if (blur == null) blur = new GlassKawaseBlurPipeline();
            blurred = blur.blur(before, beforeView, width, height, 3, 2.0F);
        } else if (mode == 2 && glowEnabled) {
            if (blur == null) blur = new GlassKawaseBlurPipeline();
            int iterations = Math.max(1, Math.min(5, Math.round(glowStrength / 2.0F)));
            blurred = blur.blur(mask, maskView, width, height, iterations,
                Math.max(0.6F, Math.min(3.0F, glowRadius / 9.0F)));
        } else {

            blurred = beforeView;
        }
        if (blurred != null) {
            overlay.render(framebuffer.getColorAttachmentView(), maskView, blurred, width, height,
                palette, mode, opacity, outlineWidth, outlineEnabled, glowEnabled,
                mode == 2 && animationSpeed > 0.0F, animationSpeed);
        }
    }

    private boolean prepareComposite() {
        if (!capturing) return false;
        if (!maskReady) {
            if (maskDiff == null) maskDiff = new MaskDiffPipeline();
            ensureMask();
            maskDiff.createMask(maskView, beforeView, afterView,
                depthBeforeView, depthAfterView, width, height);
            maskReady = true;
        }
        return true;
    }

    public void finishComposite() {
        capturing = false;
        maskReady = false;
    }

    private void ensure(int newWidth, int newHeight) {
        if (newWidth == width && newHeight == height && before != null) return;
        closeTextures();
        width = newWidth; height = newHeight;
        before = texture("hands_before", TextureFormat.RGBA8); beforeView = view(before);
        after = texture("hands_after", TextureFormat.RGBA8); afterView = view(after);
        depthBefore = texture("hands_depth_before", TextureFormat.DEPTH32); depthBeforeView = view(depthBefore);
        depthAfter = texture("hands_depth_after", TextureFormat.DEPTH32); depthAfterView = view(depthAfter);
    }

    private void ensureMask() {
        if (mask != null) return;
        mask = texture("hands_mask", TextureFormat.RGBA8);
        maskView = view(mask);
    }

    private GpuTexture texture(String name, TextureFormat format) {
        return RenderSystem.getDevice().createTexture(() -> "realclient:" + name,
            GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_COPY_SRC | GpuTexture.USAGE_TEXTURE_BINDING | GpuTexture.USAGE_RENDER_ATTACHMENT,
            format, width, height, 1, 1);
    }
    private GpuTextureView view(GpuTexture texture) { return RenderSystem.getDevice().createTextureView(texture); }
    private void closeTextures() {
        close(beforeView); close(before); beforeView = null; before = null;
        close(afterView); close(after); afterView = null; after = null;
        close(depthBeforeView); close(depthBefore); depthBeforeView = null; depthBefore = null;
        close(depthAfterView); close(depthAfter); depthAfterView = null; depthAfter = null;
        close(maskView); close(mask); maskView = null; mask = null;
        width = height = 0;
    }
    private void close(AutoCloseable resource) { try { if (resource != null) resource.close(); } catch (Exception ignored) {} }
    public void deactivate() {
        if (before == null && maskDiff == null && blur == null && overlay == null && blockHighlightHands == null) {
            capturing = false;
            maskReady = false;
            return;
        }
        invalidate();
    }

    public void invalidate() {
        closeTextures(); capturing = false; maskReady = false;
        if (maskDiff != null) { maskDiff.close(); maskDiff = null; }
        if (blur != null) { blur.close(); blur = null; }
        if (overlay != null) { overlay.close(); overlay = null; }
        if (blockHighlightHands != null) { blockHighlightHands.close(); blockHighlightHands = null; }
    }
}
