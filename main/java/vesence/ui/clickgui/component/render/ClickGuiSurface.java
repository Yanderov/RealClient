package vesence.ui.clickgui.component.render;

import java.awt.Color;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import vesence.module.Theme;
import vesence.module.impl.misc.ClickGui;
import vesence.renderengine.render.Renderer2D;
import vesence.utils.render.BorderRadius;
import vesence.utils.render.ColorUtil;

@Environment(EnvType.CLIENT)
public final class ClickGuiSurface {

    private static final boolean GUI_EDGE_OUTLINE_ENABLED = false;

    private ClickGuiSurface() {
    }

    public static void render(Renderer2D renderer, float x, float y, float width, float height) {
        render(renderer, x, y, width, height, ClickGui.getGuiCorner(), 1f);
    }

    public static void render(
            Renderer2D renderer,
            float x, float y, float width, float height,
            float corner, float blurAlpha) {
        if (renderer != null) renderer.drawGuiBackground(x, y, width, height,
                clampCorner(corner, width, height), blurAlpha);
    }

    public static void renderMainWindow(
            Renderer2D renderer,
            float x, float y, float width, float height,
            float corner, float blurAlpha, Theme theme) {
        if (renderer != null) renderer.drawGuiBackground(x, y, width, height,
                clampCorner(corner, width, height), blurAlpha);
    }

    public static void renderThemeTint(
            Renderer2D renderer,
            float x, float y, float width, float height,
            float corner, Theme theme, float alpha) {
        // Theme-tinted overlays are deliberately disabled: GUI surfaces use the
        // black minimal background or liquid glass from Renderer2D instead.
    }

    public static void renderAnimatedOutline(
            Renderer2D renderer,
            float x, float y, float width, float height,
            float corner, float alpha) {
        if (!GUI_EDGE_OUTLINE_ENABLED
                || renderer == null || !ClickGui.animatedGuiOutline.get()
                || alpha <= 0.001f) return;
        float safeCorner = clampCorner(corner, width, height);

        float speed = ClickGui.animatedGuiOutlineSpeed.get().floatValue();
        float phase = (System.currentTimeMillis() * 0.00011f * speed) % 1f;
        int outlineAlpha = Math.round(255f
                * ClickGui.animatedGuiOutlineAlpha.get().floatValue()
                * clamp01(alpha));
        int topLeft = Renderer2D.ColorUtil.getClientGradientColor(phase, outlineAlpha);
        int topRight = Renderer2D.ColorUtil.getClientGradientColor(phase + 0.25f, outlineAlpha);
        int bottomRight = ColorUtil.replAlpha(topRight, 0);
        int bottomLeft = ColorUtil.replAlpha(topLeft, 0);

        if (ClickGui.isGuiSquircle()) {
            renderer.drawSquircleGradientOutline(
                    x, y, width, height,
                    ClickGui.getGuiSquirt(), BorderRadius.all(safeCorner),
                    topLeft, topRight, bottomRight, bottomLeft, 0.9f);
        } else {
            renderer.gradientOutline(
                    x, y, width, height, safeCorner,
                    topLeft, topRight, bottomRight, bottomLeft, 0.9f, true);
        }
    }

    private static float clampCorner(float corner, float width, float height) {
        return Math.max(0f, Math.min(corner,
                Math.max(0f, Math.min(width, height) * 0.5f)));
    }

    public static float getBackgroundAlpha() {
        return clamp01(ClickGui.guiAlpha.get().floatValue());
    }

    public static float scaledBlurRadius(
            Renderer2D renderer, float logicalRadius) {
        if (renderer == null || logicalRadius <= 0f) return 0f;
        return logicalRadius * computeBlurScale(
                renderer.getCurrentTransformMatrix());
    }

    static float computeBlurScale(float[] matrix) {
        if (matrix == null || matrix.length < 9) return 1f;
        float scaleX = (float) Math.hypot(matrix[0], matrix[3]);
        float scaleY = (float) Math.hypot(matrix[1], matrix[4]);
        float scale = (scaleX + scaleY) * 0.5f;
        return Float.isFinite(scale) ? Math.max(0f, scale) : 1f;
    }

    private static float clamp01(float value) {
        return Math.max(0f, Math.min(1f, value));
    }
}
