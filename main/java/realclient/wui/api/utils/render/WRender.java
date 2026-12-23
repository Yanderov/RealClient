package realclient.wui.api.utils.render;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.util.math.MatrixStack;
import org.joml.Matrix4f;
import realclient.renderengine.render.Renderer2D;
import realclient.wui.api.utils.scissor.ScissorUtils;

/**
 * Bridges the wonderful UI (GUI-scaled coordinates + MatrixStack) onto the client's Renderer2D,
 * which works in framebuffer pixels with a 2D affine transform.
 */
public final class WRender {
    private static Renderer2D renderer;
    private static DrawContext context;
    private static float scale = 1.0f;
    private static final float[] MATRIX = new float[9];

    private WRender() {
    }

    public static void begin(Renderer2D r, DrawContext drawContext) {
        renderer = r;
        context = drawContext;
        MinecraftClient mc = MinecraftClient.getInstance();
        scale = mc.getWindow() == null ? 1.0f : (float) mc.getWindow().getScaleFactor();
        ScissorUtils.resetAll();
    }

    public static void end() {
        ScissorUtils.resetAll();
        if (renderer != null) {
            identity();
        }
        renderer = null;
        context = null;
    }

    public static Renderer2D r() {
        return renderer;
    }

    public static boolean active() {
        return renderer != null;
    }

    public static DrawContext context() {
        return context;
    }

    public static float scale() {
        return scale;
    }

    /** Loads the MatrixStack transform (GUI units) multiplied by the GUI scale into the renderer. */
    public static Renderer2D apply(MatrixStack ms) {
        Renderer2D r = renderer;
        if (r == null) return null;
        float s = scale;
        if (ms == null) {
            MATRIX[0] = s; MATRIX[1] = 0; MATRIX[2] = 0;
            MATRIX[3] = 0; MATRIX[4] = s; MATRIX[5] = 0;
        } else {
            Matrix4f m = ms.peek().getPositionMatrix();
            MATRIX[0] = s * m.m00(); MATRIX[1] = s * m.m10(); MATRIX[2] = s * m.m30();
            MATRIX[3] = s * m.m01(); MATRIX[4] = s * m.m11(); MATRIX[5] = s * m.m31();
        }
        MATRIX[6] = 0; MATRIX[7] = 0; MATRIX[8] = 1;
        r.setTransform(MATRIX);
        return r;
    }

    /** Raw framebuffer pixels, no transform. */
    public static Renderer2D identity() {
        Renderer2D r = renderer;
        if (r == null) return null;
        MATRIX[0] = 1; MATRIX[1] = 0; MATRIX[2] = 0;
        MATRIX[3] = 0; MATRIX[4] = 1; MATRIX[5] = 0;
        MATRIX[6] = 0; MATRIX[7] = 0; MATRIX[8] = 1;
        r.setTransform(MATRIX);
        return r;
    }

    /** The UI is black and white only: every color becomes the grey of the same brightness. */
    public static int mono(int c) {
        int r = (c >> 16) & 0xFF, g = (c >> 8) & 0xFF, b = c & 0xFF;
        if (true) return c;
        int l = (r * 299 + g * 587 + b * 114) / 1000;
        return (c & 0xFF000000) | (l << 16) | (l << 8) | l;
    }

    public static boolean invisible(int color) {
        return ((color >>> 24) & 0xFF) == 0;
    }
}
