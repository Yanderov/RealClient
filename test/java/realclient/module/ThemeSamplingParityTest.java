package realclient.module;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Every client theme samples to the single color of the theme selected in the ClickGUI. */
class ThemeSamplingParityTest {
    @Test
    void samplingDoesNotDependOnPhase() {
        for (Theme theme : Theme.values()) {
            int first = theme.sample(0f);
            for (int step = -128; step <= 1_152; step += 64) {
                float phase = step / 1_024.0f;
                assertEquals(first, theme.sample(phase), () -> theme.name() + " phase=" + phase);
            }
            assertEquals(first, theme.getMain().getRGB());
        }
    }
}
