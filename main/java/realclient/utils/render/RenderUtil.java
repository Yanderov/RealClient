package realclient.utils.render;

import java.awt.Color;

import net.minecraft.client.util.math.MatrixStack;
import realclient.RealClient;
import realclient.renderengine.render.Renderer2D;
import realclient.module.impl.misc.ClickGui;

/**
 * Static LunaWare-style facade for RealClient's current Renderer2D.
 * MatrixStack is accepted for source compatibility with LunaWare; RealClient
 * owns the active 2D transform stack during a Renderer2D frame.
 */
public final class RenderUtil {
    private RenderUtil() {
    }

    public static void drawBlur(float x, float y, float width, float height, float radius, MatrixStack matrices) {
        drawBlur(x, y, width, height, radius, 1.0F, matrices);
    }

    public static void drawBlur(float x, float y, float width, float height, float radius,
                                float alpha, MatrixStack matrices) {
        drawBlur(x, y, width, height, radius, alpha, 1.0F, matrices);
    }

    public static void drawBlur(float x, float y, float width, float height, float radius,
                                float alpha, float blurStrength, MatrixStack matrices) {
        Renderer2D r = renderer();
        float scaledRadius = Math.max(0.0F, radius * 0.5F);
        r.drawBlur(x, y, width, height, scaledRadius,
                new float[]{scaledRadius, scaledRadius, scaledRadius, scaledRadius},
                new Color(255, 255, 255, Math.round(255.0F * alpha)).getRGB(), blurStrength);
    }

    public static void glass(float x, float y, float width, float height, float radius, MatrixStack matrices) {
        glass(x, y, width, height, radius, new Color(255, 255, 255, 18), 1.0F,
                4.0F, 3.5F, 1.0F, 1.0F, matrices);
    }

    public static void glass(float x, float y, float width, float height, float radius,
                             float blurStrength, MatrixStack matrices) {
        glass(x, y, width, height, radius, new Color(255, 255, 255, 18), 1.0F,
                4.0F, 3.5F, 1.0F, blurStrength, matrices);
    }

    public static void glass(float x, float y, float width, float height, float radius,
                             Color tint, float alpha, MatrixStack matrices) {
        glass(x, y, width, height, radius, tint, alpha, 4.0F, 3.5F, 1.0F, 1.0F, matrices);
    }

    public static void glass(float x, float y, float width, float height, float radius,
                             Color tint, float alpha, float blurStrength, MatrixStack matrices) {
        glass(x, y, width, height, radius, tint, alpha, 4.0F, 3.5F, 1.0F, blurStrength, matrices);
    }

    public static void glass(float x, float y, float width, float height, float radius,
                             Color tint, float alpha, float distortion, float edgeLight,
                             float shine, MatrixStack matrices) {
        glass(x, y, width, height, radius, tint, alpha, distortion, edgeLight, shine, 1.0F, matrices);
    }

    public static void glass(float x, float y, float width, float height, float radius,
                             Color tint, float alpha, float distortion, float edgeLight,
                             float shine, float blurStrength, MatrixStack matrices) {
        glass(x, y, width, height, radius, tint, alpha, distortion, edgeLight, shine,
                blurStrength, distortion, true, matrices);
    }

    public static void glass(float x, float y, float width, float height, float radius,
                             Color tint, float alpha, float distortion, float edgeLight,
                             float shine, float blurStrength, float innerDistortion,
                             boolean innerBlur, MatrixStack matrices) {
        renderer().glass(x, y, width, height, radius * 0.5F, tint, alpha, distortion, edgeLight, shine,
                blurStrength, innerDistortion, innerBlur);
    }

    public static void drawLiquidGlass(float x, float y, float width, float height, float radius,
                                       Color tint, float alpha, float distortion, float edgeLight,
                                       float shine, MatrixStack matrices) {
        drawLiquidGlass(x, y, width, height, radius, tint, alpha, distortion, edgeLight, shine,
                1.0F, matrices);
    }

    public static void drawLiquidGlass(float x, float y, float width, float height, float radius,
                                       Color tint, float alpha, float distortion, float edgeLight,
                                       float shine, float blurStrength, MatrixStack matrices) {
        renderer().glass(x, y, width, height, radius * 0.5F, tint, alpha, distortion, edgeLight, shine,
                blurStrength, distortion, true);
    }

    public static void refreshGlassBackground(float blurStrength) {
        renderer().refreshGlassBackground(blurStrength);
    }

    /** LunaWare's panel helper, using the transferred Compact ClickGUI settings. */
    public static void drawInterfacePanel(float x, float y, float width, float height, float radius,
                                          float alpha, MatrixStack matrices) {
        drawInterfacePanel(x, y, width, height, radius, alpha, true, matrices);
    }

    public static void drawInterfacePanel(float x, float y, float width, float height, float radius,
                                          float alpha, boolean blurEnabled, MatrixStack matrices) {
        if (alpha <= 0.001F || width <= 0.0F || height <= 0.0F) return;
        Renderer2D r = renderer();
        r.drawGuiBackground(x, y, width, height, radius, alpha, blurEnabled);
    }

    private static Renderer2D renderer() {
        Renderer2D renderer = RealClient.getRenderer();
        if (renderer == null) throw new IllegalStateException("RealClient Renderer2D is not initialized");
        return renderer;
    }
}
