package vesence.wui.client.ui.clickgui;

import net.minecraft.client.util.math.MatrixStack;
import vesence.utils.render.ColorUtil;
import vesence.wui.api.utils.render.RenderUtils;

/**
 * ClickGUI surfaces drawn exactly like the HUD pills: blurred background + translucent dark tint of the client
 * color ({@code multDark(theme(alpha), 0.15)}), so the GUI and HUD share one look.
 */
final class GuiSurface {
    /** Alphas used by the HUD: header pill 135, row pill 85. */
    static final int PANEL_ALPHA = 135;
    static final int ROW_ALPHA = 60;
    static final int ROW_ON_ALPHA = 205;

    /** Contrast dot core for the current accent: dark on light themes, white on dark ones. */
    static int dotCore(int accent) {
        float l = (accent >> 16 & 255) * 0.299f + (accent >> 8 & 255) * 0.587f + (accent & 255) * 0.114f;
        return l > 200f ? vesence.wui.api.utils.color.ColorUtils.rgba(18, 18, 22, 255) : -1;
    }

    private GuiSurface() {
    }

    static int tint(int alpha, float alphaMul) {
        return ColorUtil.multDark(ColorUtil.theme(Math.max(0, Math.min(255, (int) (alpha * alphaMul)))), 0.15f);
    }

    static void panel(MatrixStack m, float x, float y, float w, float h, float radius, int alpha, float alphaMul, boolean blur) {
        if (alphaMul <= 0.01f) return;
        if (blur) {
            RenderUtils.drawBlur(m, x, y, w, h, radius, 10f, ColorUtil.getColor(255, 255, 255, alphaMul));
        }
        RenderUtils.drawRoundedRect(m, x, y, w, h, radius, tint(alpha, alphaMul));
    }
}
