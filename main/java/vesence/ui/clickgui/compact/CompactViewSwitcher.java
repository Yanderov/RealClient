package vesence.ui.clickgui.compact;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import vesence.module.impl.misc.ClickGui;
import vesence.renderengine.render.Renderer2D;
import vesence.ui.clickgui.component.render.ClickGuiSurface;
import vesence.utils.render.ColorUtil;
import vesence.utils.render.math.animation.anim.util.Animation2;
import vesence.utils.render.math.animation.anim.util.Easing;
import vesence.utils.render.math.animation.anim.util.Easings;
import vesence.utils.render.text.FontObject;
import vesence.utils.render.text.FontRegistry;

/** Bottom view switcher of the compact ClickGUI (HUD editor / modules / theme / settings). */
@Environment(value = EnvType.CLIENT)
public final class CompactViewSwitcher {
    private static final int SLOTS = 4;
    private static final float SLOT_W = 25.0f;
    private static final float SWITCHER_W = SLOT_W * SLOTS;
    private static final float SWITCHER_H = 29.0f;
    private static final float SWITCHER_LABEL_H = 0.0f;
    private static final float SWITCHER_BEAM_HEIGHT = 25.0f;
    private static final String[] SWITCHER_ICONS = new String[]{"f", "w", "o", "h"};
    private static final String[] SWITCHER_LABELS = new String[]{
            "Редактор HUD",
            "Модули",
            "Редактор темы",
            "Настройки"};
    private static final Animation2[] HOVER = createAnimations(SLOTS);
    private static final Animation2[] SELECT = createAnimations(SLOTS);
    private static final Animation2 SELECTION = new Animation2();
    private static final long PULSE_DURATION_MS = 460L;
    private static boolean initialized;
    private static int pulseSlot = -1;
    private static long pulseStartedAt;

    private CompactViewSwitcher() {
    }

    private static Animation2[] createAnimations(int count) {
        Animation2[] animations = new Animation2[count];
        for (int i = 0; i < count; i++) animations[i] = new Animation2();
        return animations;
    }

    public static float[] switcherBounds() {
        float x = CompactGuiScreen.x + (CompactGuiScreen.GUI_W - SWITCHER_W) * 0.5f;
        float y = CompactGuiScreen.y + 290.0f + 8.0f;
        return new float[]{x, y, SWITCHER_W, SWITCHER_H + SWITCHER_LABEL_H};
    }

    public static void renderViewSwitcher(Renderer2D renderer, int mouseX, int mouseY, float alpha) {
        float[] bounds = switcherBounds();
        float x = bounds[0];
        float y = bounds[1];
        int activeSlot = activeSlot();
        if (!initialized) {
            initialized = true;
            SELECTION.set(activeSlot);
            pulseSlot = activeSlot;
            pulseStartedAt = 0L;
            for (int i = 0; i < SLOTS; ++i) SELECT[i].set(i == activeSlot ? 1.0 : 0.0);
        }
        if (pulseSlot != activeSlot) {
            pulseSlot = activeSlot;
            pulseStartedAt = System.currentTimeMillis();
        }
        SELECTION.update();
        retarget(SELECTION, activeSlot, 0.28, Easings.CUBIC_OUT);
        for (int i = 0; i < SLOTS; ++i) {
            HOVER[i].update();
            retarget(HOVER[i], isSlotHovered(mouseX, mouseY, i) ? 1.0 : 0.0, 0.18, Easings.CUBIC_OUT);
            SELECT[i].update();
            retarget(SELECT[i], i == activeSlot ? 1.0 : 0.0, 0.22, Easings.CUBIC_OUT);
        }
        float surfaceH = SWITCHER_H + SWITCHER_LABEL_H;
        float surfaceCorner = Math.min(ClickGui.getGuiCorner(), surfaceH * 0.5f);
        renderSurface(renderer, x, y, surfaceH, surfaceCorner, alpha);
        if (ClickGui.shineGui.get()) {
            float shineInset = 1.0f;
            vesence.renderengine.render.pipeline.ShineEffectPipeline.getInstance().draw(
                    renderer,
                    x + shineInset, y + shineInset,
                    SWITCHER_W - shineInset * 2.0f,
                    surfaceH - shineInset * 2.0f,
                    Math.max(0.0f, surfaceCorner - shineInset),
                    0.25f * alpha * ClickGuiSurface.getBackgroundAlpha());
        }
        ClickGuiSurface.renderAnimatedOutline(renderer, x, y, SWITCHER_W, surfaceH, surfaceCorner, alpha);
        float indicatorCenter = x + SLOT_W * (SELECTION.get() + 0.5f);
        int accent = Renderer2D.ColorUtil.getClientColor();
        float pulseStrength = (float) Math.sin((double) (pulsePhase() * (float) Math.PI));

        float activeSelection = Math.max(0.0f, Math.min(1.0f, SELECT[activeSlot].get()));
        float glowAlpha = alpha * (0.18f + activeSelection * 0.82f);
        glowAlpha = Math.min(1.0f, glowAlpha + pulseStrength * alpha * 0.46f);
        drawLineGlow(renderer, indicatorCenter - 10.5f, y, 21.0f, SWITCHER_BEAM_HEIGHT, accent, glowAlpha);
        renderer.rect(indicatorCenter - 10.5f, y, 21.0f, 1.25f, 0.7f,
                ColorUtil.replAlpha(accent, (int) (245.0f * glowAlpha)));
        for (int i = 0; i < SLOTS; ++i) {
            float centerX = x + SLOT_W * ((float) i + 0.5f);
            float selected = Math.max(0.0f, Math.min(1.0f, SELECT[i].get()));
            float hover = HOVER[i].get();
            int color = ColorUtil.overCol(
                    ColorUtil.replAlpha(-1, (int) ((50.0f + hover * 50.0f) * alpha)),
                    ColorUtil.replAlpha(Renderer2D.ColorUtil.getClientColor(), (int) (245.0f * alpha)),
                    selected);
            float baseSize = 14.5f;
            float iconPulse = i == activeSlot ? pulseStrength * 0.12f : 0.0f;
            float iconSize = baseSize * (1.0f + selected * 0.3f + iconPulse);
            float iconY = y + 18.5f - (iconSize - baseSize) * 0.12f;
            renderer.textCenter(FontRegistry.MON, centerX, iconY, iconSize, SWITCHER_ICONS[i], color);
        }
    }

    private static void drawLineGlow(Renderer2D renderer, float x, float y, float width, float height, int accent, float alpha) {
        drawLineGlowLayer(renderer, x - 4.0f, y, width + 8.0f, height, accent, alpha, 38);
        drawLineGlowLayer(renderer, x, y, width, height * 0.78f, accent, alpha, 92);
        drawBeamFeathers(renderer, x, y, width, height, accent, alpha);
    }

    private static float pulsePhase() {
        if (pulseStartedAt == 0L) return 1.0f;
        long elapsed = System.currentTimeMillis() - pulseStartedAt;
        if (elapsed >= PULSE_DURATION_MS) return 1.0f;
        return Math.max(0.0f, Math.min(1.0f, (float) elapsed / PULSE_DURATION_MS));
    }

    private static void drawBeamFeathers(Renderer2D renderer, float x, float y, float width, float height, int accent, float alpha) {
        float tailY = y + height * 0.38f;
        drawBeamFeather(renderer, x + width * 0.08f, tailY, width * 0.14f, height * 0.34f, accent, alpha, 12);
        drawBeamFeather(renderer, x + width * 0.27f, tailY, width * 0.16f, height * 0.5f, accent, alpha, 17);
        drawBeamFeather(renderer, x + width * 0.44f, tailY, width * 0.18f, height * 0.64f, accent, alpha, 22);
        drawBeamFeather(renderer, x + width * 0.63f, tailY, width * 0.15f, height * 0.53f, accent, alpha, 16);
        drawBeamFeather(renderer, x + width * 0.8f, tailY, width * 0.12f, height * 0.38f, accent, alpha, 11);
    }

    private static void drawBeamFeather(Renderer2D renderer, float x, float y, float width, float height, int accent, float alpha, int peakAlpha) {
        renderer.verticalGradient(x, y, Math.max(1.0f, width), height,
                ColorUtil.replAlpha(accent, (int) ((float) peakAlpha * alpha)), ColorUtil.replAlpha(accent, 0));
    }

    private static void drawLineGlowLayer(Renderer2D renderer, float x, float y, float width, float height, int accent, float alpha, int peakAlpha) {
        float edge = Math.min(6.0f, width * 0.24f);
        int clear = ColorUtil.replAlpha(accent, 0);
        int glow = ColorUtil.replAlpha(accent, (int) ((float) peakAlpha * alpha));
        renderer.gradient(x, y, edge, height, clear, glow, clear, clear);
        renderer.verticalGradient(x + edge, y, width - edge * 2.0f, height, glow, clear);
        renderer.gradient(x + width - edge, y, edge, height, glow, clear, clear, clear);
    }

    private static void renderSurface(Renderer2D renderer, float x, float y, float surfaceH, float surfaceCorner, float alpha) {
        vesence.module.Theme activeTheme = vesence.module.impl.visuals.ThemeModule.getCurrentTheme();
        ClickGuiSurface.renderMainWindow(
                renderer, x, y, SWITCHER_W, surfaceH,
                surfaceCorner, alpha * CompactGuiScreen.getWindowBlurAlpha(),
                activeTheme);
    }

    private static void retarget(Animation2 animation, double target, double duration, Easing easing) {
        if (Math.abs(animation.getToValue() - target) > 1.0E-4) {
            animation.run(target, duration, easing);
        }
    }

    public static boolean handleSwitcherClick(float mouseX, float mouseY, int button) {
        if (button != 0) return false;
        CompactGuiScreen.BottomTab[] tabs = CompactGuiScreen.BottomTab.values();
        for (int i = 0; i < SLOTS; ++i) {
            if (!isSlotHovered(mouseX, mouseY, i)) continue;
            CompactGuiScreen.selectBottomTab(tabs[i]);
            return true;
        }
        return false;
    }

    public static void resetViewSwitcherAnimationState() {
        int activeSlot = activeSlot();
        initialized = true;
        SELECTION.set(activeSlot);
        pulseSlot = activeSlot;
        pulseStartedAt = 0L;
        for (int i = 0; i < SLOTS; i++) {
            HOVER[i].set(0.0);
            SELECT[i].set(i == activeSlot ? 1.0 : 0.0);
        }
    }

    private static int activeSlot() {
        return CompactGuiScreen.getActiveBottomTab().ordinal();
    }

    private static boolean isSlotHovered(float mouseX, float mouseY, int slot) {
        float[] bounds = switcherBounds();
        return CompactGuiRender.isHovered(mouseX, mouseY, bounds[0] + (float) slot * SLOT_W, bounds[1], SLOT_W, SWITCHER_H);
    }
}
