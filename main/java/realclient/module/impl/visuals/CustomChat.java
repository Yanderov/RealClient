package realclient.module.impl.visuals;

import java.util.ArrayList;
import java.util.List;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.screen.ChatScreen;
import realclient.event.EventInit;
import realclient.event.render.EventScreenPre;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.module.api.setting.impl.SliderSetting;
import realclient.renderengine.render.Renderer2D;
import realclient.utils.render.ColorUtil;
import realclient.utils.render.math.animation.anim.util.Animation2;
import realclient.utils.render.math.animation.anim.util.Easings;

/**
 * Client-styled chat: the vanilla per-line black stripes are replaced by one rounded panel with a theme accent,
 * and the input line gets a rounded field. Vanilla text, links and hover still work as usual.
 */
@IModule(name = "Custom Chat", description = "Красивый чат в стиле клиента (управляется в Beautify)", category = Category.VISUALS, bind = -1)
@Environment(EnvType.CLIENT)
public final class CustomChat extends Module {
    private static CustomChat instance;

    public static final SliderSetting opacity = new SliderSetting("Прозрачность чата", 0.75, 0.1, 1.0, 0.05, true);
    public static final BooleanSetting inputField = new BooleanSetting("Поле ввода чата", true);

    // filled by the chat backend mixin during the frame, drawn (behind the text) on the next frame
    private static final Object LOCK = new Object();
    private static float capMinX, capMinY, capMaxX, capMaxY, capAlpha;
    private static boolean capAny;
    private static final List<float[]> capBars = new ArrayList<>();
    private static float pubMinX, pubMinY, pubMaxX, pubMaxY, pubAlpha;
    private static boolean pubAny;
    private static final List<float[]> pubBars = new ArrayList<>();

    private final Animation2 fieldAnim = new Animation2();

    public CustomChat() {
        instance = this;
        this.defaultEnabled = true;
        this.hiddenFromGui = true;
        fieldAnim.set(0.0);
    }

    public static boolean isActive() {
        CustomChat module = instance;
        return module != null && module.enable && Beautify.chat();
    }

    public static boolean styleInputField() {
        return isActive() && inputField.get();
    }

    public static void beginCapture() {
        synchronized (LOCK) {
            capAny = false;
            capAlpha = 0f;
            capBars.clear();
        }
    }

    /** Called for every background fill of the chat, already transformed to GUI coordinates. */
    public static void recordFill(float x1, float y1, float x2, float y2, int argb) {
        float minX = Math.min(x1, x2), maxX = Math.max(x1, x2);
        float minY = Math.min(y1, y2), maxY = Math.max(y1, y2);
        float alpha = ((argb >>> 24) & 0xFF) / 255f;
        synchronized (LOCK) {
            if (maxX - minX < 6f) {
                // narrow fills are the scrollbar
                capBars.add(new float[]{minX, minY, maxX, maxY, alpha});
                return;
            }
            if (!capAny) {
                capMinX = minX;
                capMinY = minY;
                capMaxX = maxX;
                capMaxY = maxY;
                capAny = true;
            } else {
                capMinX = Math.min(capMinX, minX);
                capMinY = Math.min(capMinY, minY);
                capMaxX = Math.max(capMaxX, maxX);
                capMaxY = Math.max(capMaxY, maxY);
            }
            capAlpha = Math.max(capAlpha, alpha);
        }
    }

    public static void endCapture() {
        synchronized (LOCK) {
            pubAny = capAny;
            pubMinX = capMinX;
            pubMinY = capMinY;
            pubMaxX = capMaxX;
            pubMaxY = capMaxY;
            pubAlpha = capAlpha;
            pubBars.clear();
            pubBars.addAll(capBars);
        }
    }

    @EventInit
    public void onPreRender(EventScreenPre event) {
        if (mc.getWindow() == null) return;
        Renderer2D r = event.renderer();
        float sf = (float) mc.getWindow().getScaleFactor();
        int theme = Renderer2D.ColorUtil.getClientColor();
        float bgOpacity = (float) Math.max(0.05, mc.options.getTextBackgroundOpacity().getValue());

        float minX, minY, maxX, maxY, alpha;
        boolean any;
        List<float[]> bars;
        synchronized (LOCK) {
            any = pubAny;
            minX = pubMinX;
            minY = pubMinY;
            maxX = pubMaxX;
            maxY = pubMaxY;
            alpha = Math.min(1f, pubAlpha / bgOpacity);
            bars = new ArrayList<>(pubBars);
        }

        if (!Beautify.chat()) return;
        if (any && alpha > 0.01f) {
            float pad = 2f * sf;
            float x = minX * sf - pad;
            float y = minY * sf - pad;
            float w = (maxX - minX) * sf + pad * 2f;
            float h = (maxY - minY) * sf + pad * 2f;
            float a = alpha * opacity.get().floatValue();
            // Square translucent panel (same size as the vanilla bars): glass or blur per Beautify shader, tinted with the theme
            float radius = 0.0f;
            if (Beautify.isGlass()) {
                r.glass(x, y, w, h, radius, ColorUtil.glassTint(), a,
                        realclient.module.impl.misc.ClickGui.silaBlurs.get().floatValue(), 2f, 1.0f, 0.2f, 18f, true);
                r.rect(x, y, w, h, radius, ColorUtil.multDark(ColorUtil.theme((int) (65 * a)), 0.30f));
            } else {
                r.blur(x, y, w, h, 10f, radius, a);
                r.rect(x, y, w, h, radius, ColorUtil.multDark(ColorUtil.theme((int) (105 * a)), 0.45f));
            }
        }
        for (float[] bar : bars) {
            float a = Math.min(1f, bar[4] * 2f);
            if (a < 0.02f) continue;
            r.rect(bar[0] * sf, bar[1] * sf, Math.max(1.5f * sf, (bar[2] - bar[0]) * sf), (bar[3] - bar[1]) * sf,
                    0.0f, ColorUtil.replAlpha(theme, (int) (200 * a)));
        }

        boolean chatOpen = mc.currentScreen instanceof ChatScreen;
        fieldAnim.update();
        double fieldTarget = chatOpen && inputField.get() ? 1.0 : 0.0;
        if (Beautify.animateChat()) fieldAnim.run(fieldTarget, 0.18, Easings.CUBIC_OUT, true);
        else fieldAnim.set(fieldTarget);
        float fa = (float) fieldAnim.get();
        if (fa > 0.01f) {
            float guiW = mc.getWindow().getScaledWidth();
            float guiH = mc.getWindow().getScaledHeight();
            float x = 2f * sf;
            float y = (guiH - 14f) * sf + (1f - fa) * 8f * sf;
            float w = (guiW - 4f) * sf;
            float h = 12f * sf;
            if (Beautify.isGlass()) {
                r.glass(x, y, w, h, 0.0f, ColorUtil.glassTint(), fa,
                        realclient.module.impl.misc.ClickGui.silaBlurs.get().floatValue(), 2f, 1.0f, 0.2f, 18f, true);
                r.rect(x, y, w, h, 0.0f, ColorUtil.multDark(ColorUtil.theme((int) (75 * fa)), 0.30f));
            } else {
                r.blur(x, y, w, h, 10f, 0.0f, fa);
                r.rect(x, y, w, h, 0.0f, ColorUtil.multDark(ColorUtil.theme((int) (120 * fa)), 0.45f));
            }
        }
    }
}
