package realclient.utils.render.text;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import realclient.renderengine.render.Renderer2D;

@Environment(EnvType.CLIENT)
public final class TextEdgeFade {

    private TextEdgeFade() {
    }

    public static void draw(Renderer2D renderer, FontObject font, String text,
                            float x, float baseline, float size, int color,
                            float letterSpacing, float visibleWidth, float fadeWidth) {
        if (text == null || text.isEmpty() || visibleWidth <= 0f) return;
        renderer.text(font, x, baseline, size, text, color, letterSpacing);
    }

    public static float pingPongOffset(float overflow, long elapsed, long delay) {
        if (overflow <= 0f || elapsed < delay) return 0f;
        float travel = Math.min(overflow, 18f);
        long phase = (elapsed - delay) % 2800L;
        if (phase < 450L) return 0f;
        if (phase < 1250L) return travel * smoothStep((phase - 450L) / 800f);
        if (phase < 1700L) return travel;
        if (phase < 2500L) return travel * (1f - smoothStep((phase - 1700L) / 800f));
        return 0f;
    }

    private static float smoothStep(float value) {
        float t = Math.max(0f, Math.min(1f, value));
        return t * t * (3f - 2f * t);
    }
}
