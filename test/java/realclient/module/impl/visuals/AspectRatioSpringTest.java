package realclient.module.impl.visuals;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class AspectRatioSpringTest {
    @Test
    void reachesTargetWithoutOvershootAndWithoutJumps() {
        AspectRatio ratio = new AspectRatio();
        float previous = ratio.animatedScale();
        float maxFrameStep = 0.0f;
        for (int frame = 0; frame < 120; frame++) { // 2 s at 60 fps
            ratio.stepSpring(1.333f, 1.0f / 60.0f);
            float value = ratio.animatedScale();
            assertTrue(value <= 1.3331f, "overshoot " + value);
            maxFrameStep = Math.max(maxFrameStep, Math.abs(value - previous));
            previous = value;
        }
        assertEquals(1.333f, ratio.animatedScale(), 1.0E-3f);
        assertTrue(maxFrameStep < 0.05f, "jump per frame " + maxFrameStep);
    }

    @Test
    void frameRateIndependent() {
        AspectRatio a = new AspectRatio();
        AspectRatio b = new AspectRatio();
        for (int i = 0; i < 30; i++) a.stepSpring(2.0f, 1.0f / 30.0f);
        for (int i = 0; i < 144; i++) b.stepSpring(2.0f, 1.0f / 144.0f);
        assertEquals(a.animatedScale(), b.animatedScale(), 0.01f);
    }
}
