package realclient.wui.api.utils.render.fonts.msdf;

import java.util.HashMap;
import net.minecraft.client.util.math.MatrixStack;

public class Fonts {
    private static final HashMap<String, MsdfFont> loadedFonts = new HashMap<>();
    private static final HashMap<String, Font[]> fontCache = new HashMap<>();
    private static final HashMap<String, Long> failedAt = new HashMap<>();
    private static final long RETRY_COOLDOWN_MS = 5000L;

    private static void loadFont(String name) {
        Long lastFail = failedAt.get(name);
        if (lastFail != null && System.currentTimeMillis() - lastFail < RETRY_COOLDOWN_MS) return;
        try {
            MsdfFont msdfFont = MsdfFont.load(name);
            loadedFonts.put(name, msdfFont);
            Font[] fonts = new Font[100];
            for (int i = 8; i < 100; i++) {
                fonts[i] = new Font(msdfFont, i);
            }
            fontCache.put(name, fonts);
            failedAt.remove(name);
        } catch (Exception e) {
            failedAt.put(name, System.currentTimeMillis());
            System.err.println("[Fonts] Failed to load " + name + ": " + e.getMessage());
        }
    }

    private static final HashMap<String, String> RESOLVED_NAMES = new HashMap<>();

    private static String resolveName(String name) {
        return RESOLVED_NAMES.computeIfAbsent(name == null ? "" : name, requested -> {
            String clean = requested.replace(".ttf", "");
            switch (clean) {
                case "energy": case "icon": case "icon1": case "iconnew": case "logo":
                case "sf_regular": case "suisse": case "wave":
                    return clean;
                default:
                    return "suisse";
            }
        });
    }

    public static Font getFont(String name, int size) {
        String cleanName = resolveName(name);
        if (size < 8) size = 8;
        if (size >= 100) size = 99;
        Font[] fonts = fontCache.get(cleanName);
        if (fonts == null) {
            loadFont(cleanName);
            fonts = fontCache.get(cleanName);
        }
        return fonts == null ? null : fonts[size];
    }

    public static void drawStringWithFade(Font font, String text, float x, float y, float maxWidth, int color) {
        if (font == null) return;
        font.drawStringWithFade(new MatrixStack(), text, x, y, maxWidth, color);
    }
}
