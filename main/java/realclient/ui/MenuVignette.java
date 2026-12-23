package realclient.ui;

import realclient.renderengine.render.Renderer2D;
import realclient.utils.render.ColorUtil;
import realclient.utils.render.MonoColor;

final class MenuVignette {

    static final float BASE_AMOUNT = 0.0f;

    private MenuVignette() {
    }

    static void draw(Renderer2D renderer, int width, int height, float amount) {
        float mix = Math.max(0f, Math.min(1f, amount));
        if (mix <= 0.001f) return;

        float shaped = smooth(mix);
        int center = Math.round(82f * shaped);
        int edge = Math.round(182f * shaped);
        int clear = MonoColor.getColor(0, 0, 0, 0);
        int dark = MonoColor.getColor(0, 0, 0, edge);

        renderer.rect(0, 0, width, height, 0, MonoColor.getColor(0, 0, 0, center));
        float horizontalBand = width * 0.22f;
        float verticalBand = height * 0.24f;
        renderer.gradient(0, 0, width, verticalBand, 0, dark, dark, clear, clear);
        renderer.gradient(0, height - verticalBand, width, verticalBand, 0, clear, clear, dark, dark);
        renderer.gradient(0, 0, horizontalBand, height, 0, dark, clear, clear, dark);
        renderer.gradient(width - horizontalBand, 0, horizontalBand, height, 0, clear, dark, dark, clear);

        float blackout = smooth((mix - 0.68f) / 0.32f);
        if (blackout > 0.001f) {
            renderer.rect(0, 0, width, height, 0,
                    MonoColor.getColor(0, 0, 0, Math.round(255f * blackout)));
        }
    }

    static float smooth(float progress) {
        float p = Math.max(0f, Math.min(1f, progress));
        return p * p * (3f - 2f * p);
    }
}
