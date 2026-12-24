package realclient.ui;

import java.util.List;
import net.minecraft.client.MinecraftClient;
import realclient.RealClient;
import realclient.renderengine.MainFramebufferBridge;
import realclient.renderengine.providers.GlState;
import realclient.renderengine.render.Renderer2D;
import realclient.renderengine.render.pipeline.FrameBlurCache;
import realclient.utils.render.ColorUtil;

/**
 * Inventory / chest background drawn by the client's own renderer in the HUD pill style (blurred panel tinted with
 * the theme, rounded slot cells), not with Minecraft's GUI sprites.
 */
public final class ContainerStyle {
    private ContainerStyle() {
    }

    /** All sizes are GUI units; slots are x, y of the 16x16 item area. */
    public static void draw(MinecraftClient client, int x, int y, int width, int height,
                            List<int[]> slots, int[] doll, float appear) {
        if (client.getWindow() == null || appear <= 0.01f) return;
        int fbW = client.getWindow().getFramebufferWidth();
        int fbH = client.getWindow().getFramebufferHeight();
        if (fbW <= 0 || fbH <= 0) return;
        float sf = (float) client.getWindow().getScaleFactor();

        GlState.Snapshot snapshot = GlState.push();
        try {
            MainFramebufferBridge.bind(client);
            RealClient.ensureRendererInitialized();
            Renderer2D r = RealClient.getRenderer();
            if (r == null) return;
            r.begin(fbW, fbH);
            try {
                FrameBlurCache.invalidateSourceSnapshot();
                float px = x * sf;
                float py = y * sf;
                float pw = width * sf;
                float ph = height * sf;
                float radius = 6f * sf;
                if (realclient.module.impl.visuals.Beautify.isGlass()) {
                    r.glass(px, py, pw, ph, radius, ColorUtil.glassTint(), appear,
                            realclient.module.impl.misc.ClickGui.silaBlurs.get().floatValue(),
                            2f, 1.0f, 0.2f, 35f, true);
                    r.rect(px, py, pw, ph, radius, ColorUtil.multDark(ColorUtil.theme((int) (105 * appear)), 0.42f));
                } else {
                    r.blur(px, py, pw, ph, 10f, radius, appear);
                    r.rect(px, py, pw, ph, radius, ColorUtil.multDark(ColorUtil.theme((int) (165 * appear)), 0.42f));
                }
                if (!realclient.module.impl.visuals.Beautify.isGlass()) {
                    r.rectOutline(px, py, pw, ph, radius, ColorUtil.theme((int) (110 * appear)), sf);
                }
                if (doll != null) {
                    r.rect((x + doll[0]) * sf, (y + doll[1]) * sf, doll[2] * sf, doll[3] * sf, 4f * sf,
                            ColorUtil.getColor(0, 0, 0, (int) (70 * appear)));
                }
                int cell = ColorUtil.getColor(255, 255, 255, (int) (20 * appear));
                for (int[] slot : slots) {
                    r.rect((x + slot[0] - 1) * sf, (y + slot[1] - 1) * sf, 18f * sf, 18f * sf, 3.5f * sf, cell);
                }
            } finally {
                r.end();
            }
        } catch (Exception error) {
            System.err.println("[RealClient] Container style error: " + error.getMessage());
        } finally {
            GlState.pop(snapshot);
        }
    }
}
