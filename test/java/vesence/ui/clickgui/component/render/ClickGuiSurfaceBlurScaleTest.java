package vesence.ui.clickgui.component.render;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ClickGuiSurfaceBlurScaleTest {

    @Test
    void followsUniformClickGuiScale() {
        float[] matrix = {
                0.5f, 0.0f, 120.0f,
                0.0f, 0.5f, 80.0f,
                0.0f, 0.0f, 1.0f
        };

        assertEquals(0.5f,
                ClickGuiSurface.computeBlurScale(matrix), 0.0001f);
    }

    @Test
    void includesFramebufferAndUserScale() {
        float[] matrix = {
                1.5f, 0.0f, 0.0f,
                0.0f, 1.5f, 0.0f,
                0.0f, 0.0f, 1.0f
        };

        assertEquals(1.5f,
                ClickGuiSurface.computeBlurScale(matrix), 0.0001f);
    }

    @Test
    void supportsRotatedClickGuiTransforms() {
        float[] matrix = {
                0.0f, -2.0f, 0.0f,
                2.0f, 0.0f, 0.0f,
                0.0f, 0.0f, 1.0f
        };

        assertEquals(2.0f,
                ClickGuiSurface.computeBlurScale(matrix), 0.0001f);
    }
}
