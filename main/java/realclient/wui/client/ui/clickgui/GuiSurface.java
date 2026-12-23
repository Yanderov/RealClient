package realclient.wui.client.ui.clickgui;

import net.minecraft.client.util.math.MatrixStack;
import realclient.module.impl.misc.ClickGui;
import realclient.renderengine.render.Renderer2D;
import realclient.utils.render.ColorUtil;
import realclient.wui.api.utils.render.RenderUtils;
import realclient.wui.api.utils.render.WRender;

/**
 * ClickGUI surfaces drawn exactly like the HUD pills: blurred background + translucent dark tint of the client
 * color ({@code multDark(theme(alpha), 0.15)}), so the GUI and HUD share one look.
 */
final class GuiSurface {
    /** Alphas used by the HUD: header pill 135, row pill 85. */
    static final int PANEL_ALPHA = 135;
    static final int ROW_ALPHA = 60;
    static final int ROW_ON_ALPHA = 205;


    private GuiSurface() {
    }

    static int tint(int alpha, float alphaMul) {
        return ColorUtil.multDark(ColorUtil.theme(Math.max(0, Math.min(255, (int) (alpha * alphaMul)))), 0.15f);
    }

    static void panel(MatrixStack m, float x, float y, float w, float h, float radius, int alpha, float alphaMul, boolean blur) {
        if (alphaMul <= 0.01f) return;
        if (ClickGui.isGlassStyle()) {
            Renderer2D r = WRender.apply(m);
            if (r != null) {
                r.glass(x, y, w, h, radius, new java.awt.Color(255, 255, 255, 10), alphaMul,
                        ClickGui.silaBlurs.get().floatValue(), 2f, 1.0f, 0.2f, 35f, true);
            }
            RenderUtils.drawRoundedRect(m, x, y, w, h, radius, tint(Math.max(0, (int) (alpha * 0.55f)), alphaMul));
            int glassEdge = ColorUtil.getColor(255, 255, 255, (int) (90 * alphaMul));
            RenderUtils.drawRoundedRectOutline(m, x, y, w, h, radius, 1f,
                    glassEdge, glassEdge, glassEdge, glassEdge);
            return;
        }
        if (blur) {
            RenderUtils.drawBlur(m, x, y, w, h, radius, 10f, ColorUtil.getColor(255, 255, 255, alphaMul));
        }
        RenderUtils.drawRoundedRect(m, x, y, w, h, radius, tint(alpha, alphaMul));
    }
}
