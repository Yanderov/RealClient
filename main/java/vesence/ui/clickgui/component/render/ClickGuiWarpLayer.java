package vesence.ui.clickgui.component.render;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import vesence.renderengine.providers.UiWarpContext;
import vesence.renderengine.render.Renderer2D;

@Environment(EnvType.CLIENT)
public final class ClickGuiWarpLayer {
    private static boolean warping;

    private ClickGuiWarpLayer() {
    }

    public static boolean isWarping() {
        return warping;
    }

    public static void render(
            Renderer2D renderer,
            float x, float y, float width, float height,
            float topScale, float bottomScale,
            float verticalScale, float offsetY,
            Runnable content) {
        if (renderer == null || content == null || width <= 0f || height <= 0f) {
            return;
        }

        float[] transform = renderer.getCurrentTransformMatrix();
        if (Math.abs(transform[1]) > 1.0e-4f
                || Math.abs(transform[3]) > 1.0e-4f
                || Math.abs(transform[0]) < 1.0e-4f
                || Math.abs(transform[4]) < 1.0e-4f) {
            content.run();
            return;
        }

        float sourceLeft = transform[0] * x + transform[2];
        float sourceTop = transform[4] * y + transform[5];
        float sourceRight = transform[0] * (x + width) + transform[2];
        float sourceBottom = transform[4] * (y + height) + transform[5];
        if (sourceRight < sourceLeft) {
            float swap = sourceLeft;
            sourceLeft = sourceRight;
            sourceRight = swap;
        }
        if (sourceBottom < sourceTop) {
            float swap = sourceTop;
            sourceTop = sourceBottom;
            sourceBottom = swap;
        }

        renderer.flush();
        UiWarpContext.begin(
                sourceLeft,
                sourceTop,
                sourceRight - sourceLeft,
                sourceBottom - sourceTop,
                topScale,
                bottomScale,
                verticalScale,
                Math.abs(transform[4]) * offsetY);
        warping = true;
        try {
            content.run();
        } finally {
            try {
                renderer.flush();
            } finally {
                warping = false;
                UiWarpContext.end();
            }
        }
    }
}
