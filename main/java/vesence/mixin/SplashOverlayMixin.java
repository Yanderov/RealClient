package vesence.mixin;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.SplashOverlay;
import net.minecraft.resource.ResourceReload;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import vesence.Vesence;
import vesence.renderengine.MainFramebufferBridge;
import vesence.renderengine.providers.GlState;
import vesence.renderengine.render.Renderer2D;
import vesence.utils.render.ColorUtil;
import vesence.utils.render.text.FontRegistry;
import vesence.utils.render.ttf.TtfFonts;

@Environment(EnvType.CLIENT)
@Mixin(SplashOverlay.class)
public abstract class SplashOverlayMixin {

    @Shadow private MinecraftClient client;
    @Shadow private ResourceReload reload;
    @Shadow private boolean reloading;
    @Shadow private float progress;
    @Shadow private long reloadCompleteTime;
    @Shadow private long reloadStartTime;

    @Unique private boolean vesence$textureCacheInvalidatedAfterReload;
    @Unique private long vesence$visualStartNanos;
    @Unique private long vesence$loaderLastFrameNanos;
    @Unique private float vesence$loaderVisualProgress;

    @Inject(method = "tick", at = @At("TAIL"), require = 0, expect = 0)
    private void vesence$afterReloadTick(CallbackInfo ci) {
        if (!vesence$textureCacheInvalidatedAfterReload && this.reloadCompleteTime != -1L) {
            Renderer2D.clearImageTextureCache();
            vesence$textureCacheInvalidatedAfterReload = true;
        }
    }

    @Inject(method = "render", at = @At("HEAD"), cancellable = true, require = 0, expect = 0)
    private void vesence$customSplash(DrawContext context, int mouseX, int mouseY, float deltaTicks, CallbackInfo ci) {
        if (!Vesence.isModInitialized()) return;
        MinecraftClient mc = this.client;
        if (mc == null || mc.getWindow() == null) return;

        long now = net.minecraft.util.Util.getMeasuringTimeMs();
        if (this.reloading && this.reloadStartTime == -1L) this.reloadStartTime = now;

        float fadeOut = this.reloadCompleteTime > -1L ? (now - this.reloadCompleteTime) / 1000f : -1f;
        float fadeIn = this.reloadStartTime > -1L ? (now - this.reloadStartTime) / 500f : -1f;

        float alpha;
        if (fadeOut >= 1f) {
            alpha = 1f - MathHelper.clamp(fadeOut - 1f, 0f, 1f);
        } else if (this.reloading) {
            alpha = MathHelper.clamp(fadeIn, 0f, 1f);
        } else {
            alpha = 1f;
        }

        float target = this.reload.getProgress();
        this.progress = MathHelper.clamp(this.progress * 0.95f + target * 0.05000001f, 0f, 1f);

        ci.cancel();

        int width = mc.getWindow().getFramebufferWidth();
        int height = mc.getWindow().getFramebufferHeight();
        if (width <= 0 || height <= 0) return;

        if (fadeOut >= 1f && mc.currentScreen != null) {
            try { mc.currentScreen.render(context, 0, 0, deltaTicks); } catch (Exception ignored) {}
        }

        vesence$draw(mc, width, height, alpha);

        if (fadeOut >= 2f) {
            mc.setOverlay(null);
        }
    }

    private void vesence$draw(MinecraftClient mc, int width, int height, float alpha) {
        GlState.Snapshot snapshot = GlState.push();
        try {
            MainFramebufferBridge.bind(mc);

            Vesence.ensureRendererInitialized();
            Renderer2D r = Vesence.getRenderer();
            if (r != null) {
                r.begin(width, height);
                try {
                    vesence$renderContent(r, width, height, alpha);
                } finally {
                    r.end();
                }
            }
        } catch (Exception e) {
            System.err.println("[RealClient] SplashOverlay render error: " + e.getMessage());
        } finally {
            GlState.pop(snapshot);
        }
    }

    private void vesence$renderContent(Renderer2D r, int sw, int sh, float alpha) {
        float a = MathHelper.clamp(alpha, 0f, 1f);
        if (a <= 0.001f) return;

        r.pushAlpha(a);

        Identifier bg = Identifier.of("vesence", "images/main_menu/background.png");
        r.drawImage(bg, 0, 0, sw, sh);
        r.rect(0, 0, sw, sh, 0, ColorUtil.getColor(0, 160));
        r.gradient(0, 0, sw, sh, 0,
                ColorUtil.getColor(255, 255, 255, 34), ColorUtil.getColor(255, 255, 255, 34),
                ColorUtil.getColor(255, 0), ColorUtil.getColor(255, 0));

        float cx = sw / 2f;
        float naturalScale = Math.min(sh / 1080f, sw / 1920f);
        float scale = MathHelper.clamp(naturalScale, 0.72f, 1.8f);
        float loaderNaturalScale = Math.min(sh / 854f, sw / 1260f);
        float loaderScale = MathHelper.clamp(loaderNaturalScale, 0.68f, 1.8f);

        // Bar, glow and brand gradient follow the theme picked in the GUI (default lavender
        // until the config is applied), not a hardcoded colour.
        int theme = Renderer2D.ColorUtil.getClientColor();
        int accent = theme;
        int accentDark = ColorUtil.multDark(theme, 0.7f);

        long animationNow = System.nanoTime();
        if (vesence$visualStartNanos == 0L) {
            vesence$visualStartNanos = animationNow;
        }
        float elapsed = (animationNow - vesence$visualStartNanos) / 1_000_000_000f;
        float frameSeconds = vesence$loaderLastFrameNanos == 0L
                ? 0f
                : MathHelper.clamp((animationNow - vesence$loaderLastFrameNanos) / 1_000_000_000f,
                0f, 0.1f);
        vesence$loaderLastFrameNanos = animationNow;
        float rawProgress = MathHelper.clamp(this.progress, 0f, 1f);
        float timeline = MathHelper.clamp((elapsed - 0.10f) / 1.35f, 0f, 1f);
        float visibleProgressCap = vesence$smootherStep(timeline);
        float targetProgress = Math.max(vesence$loaderVisualProgress,
                Math.min(rawProgress, visibleProgressCap));
        float progressFollow = 1f - (float) Math.exp(-12f * frameSeconds);
        vesence$loaderVisualProgress +=
                (targetProgress - vesence$loaderVisualProgress) * progressFollow;
        if (targetProgress >= 0.999f && 1f - vesence$loaderVisualProgress < 0.0005f) {
            vesence$loaderVisualProgress = 1f;
        }
        float normalizedProgress = MathHelper.clamp(vesence$loaderVisualProgress, 0f, 1f);
        float titleIntro = vesence$smoothStep(MathHelper.clamp(elapsed / 0.65f, 0f, 1f));
        float loaderIntro = vesence$smoothStep(MathHelper.clamp((elapsed - 0.16f) / 0.62f, 0f, 1f));

        float titleY = sh * 0.47f;
        float titleSize = 68f * scale;
        String prefix = this.reloading ? "Changing " : "Loading";
        String brand = this.reloading ? "resource packs" : "";
        float prefixWidth = r.measureText(FontRegistry.MONTSERRAT, prefix, titleSize).width;
        float brandWidth = r.measureText(FontRegistry.MONTSERRAT, brand, titleSize).width;
        float titleX = cx - (prefixWidth + brandWidth) / 2f;
        // No percent numbers and no animated dots: just the status line and the filling bar.
        String status;
        if (this.reloading) {
            status = normalizedProgress >= 0.999f
                    ? "Finishing resource reload"
                    : "Applying selected resource packs";
        } else {
            status = normalizedProgress >= 0.999f
                    ? "Finishing setup"
                    : "Preparing for launch";
        }

        r.pushAlpha(titleIntro);
        r.pushTranslation(0f, (1f - titleIntro) * 18f * scale);
        r.text(FontRegistry.MONTSERRAT, titleX, titleY, titleSize, prefix,
                ColorUtil.getColor(255, 255, 255, 145));
        r.text(FontRegistry.MONTSERRAT, titleX + prefixWidth, titleY, titleSize, brand,
                new int[]{accent, accentDark}, 5f);
        r.textCenter(FontRegistry.SF_MEDIUM, cx, titleY + 42f * scale, 29f * scale,
                status, ColorUtil.getColor(255, 255, 255, 125));
        r.popTransform();
        r.popAlpha();

        float barW = Math.min(sw * 0.56f, sw - 140f * loaderScale);
        float barH = 13f * loaderScale;
        float barX = cx - barW / 2f;
        float barY = sh - 57f * loaderScale;
        float barRadius = barH / 2f;

        r.pushAlpha(loaderIntro);
        r.pushTranslation(0f, (1f - loaderIntro) * 16f * loaderScale);
        r.rect(barX, barY, barW, barH, barRadius,
                (theme & 0x00FFFFFF) | (28 << 24));
        r.rectOutline(barX, barY, barW, barH, barRadius,
                (theme & 0x00FFFFFF) | (80 << 24), 0.6f * loaderScale);
        float innerInsetX = 6f * loaderScale;
        float innerInsetY = 3.5f * loaderScale;
        float fillW = Math.max(0f, (barW - innerInsetX * 2f) * normalizedProgress);
        if (fillW > 0.01f) {
            r.shadow(barX + innerInsetX, barY + innerInsetY, fillW,
                    6f * loaderScale, 3f * loaderScale, 7f * loaderScale, 0f,
                    (theme & 0x00FFFFFF) | (130 << 24));
            r.rect(barX + innerInsetX, barY + innerInsetY, fillW,
                    6f * loaderScale, 3f * loaderScale,
                    (theme & 0x00FFFFFF) | (248 << 24));
        }

        r.popTransform();
        r.popAlpha();

        r.popAlpha();
    }

    @Unique
    private static float vesence$smoothStep(float value) {
        return value * value * (3f - 2f * value);
    }

    @Unique
    private static float vesence$smootherStep(float value) {
        return value * value * value * (value * (value * 6f - 15f) + 10f);
    }

    @Unique
    private static float vesence$easeOutBack(float value) {
        float c1 = 1.70158f;
        float c3 = c1 + 1f;
        float shifted = value - 1f;
        return 1f + c3 * shifted * shifted * shifted + c1 * shifted * shifted;
    }
}
