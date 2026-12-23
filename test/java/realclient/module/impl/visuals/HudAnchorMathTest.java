package realclient.module.impl.visuals;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class HudAnchorMathTest {

    @Test
    void keepsElementCenterOnScreenCenterWhenWidthChanges() {
        assertEquals(860.0f, HudAnchorMath.anchoredPosition(
                1920.0f, 200.0f, 0.5f, 0.0f, HudAnchorMath.Alignment.CENTER), 0.0001f);
        assertEquals(810.0f, HudAnchorMath.anchoredPosition(
                1920.0f, 300.0f, 0.5f, 0.0f, HudAnchorMath.Alignment.CENTER), 0.0001f);
    }

    @Test
    void keepsMarginsOnLeftAndRightAcrossResolutionChanges() {
        assertEquals(8.0f, HudAnchorMath.anchoredPosition(
                1280.0f, 300.0f, 0.0f, 8.0f, HudAnchorMath.Alignment.START), 0.0001f);
        assertEquals(972.0f, HudAnchorMath.anchoredPosition(
                1280.0f, 300.0f, 1.0f, -8.0f, HudAnchorMath.Alignment.END), 0.0001f);
    }

    @Test
    void supportsStartAndEndAlignmentOnQuarterGuides() {
        assertEquals(480.0f, HudAnchorMath.anchoredPosition(
                1920.0f, 240.0f, 0.25f, 0.0f, HudAnchorMath.Alignment.START), 0.0001f);
        assertEquals(1200.0f, HudAnchorMath.anchoredPosition(
                1920.0f, 240.0f, 0.75f, 0.0f, HudAnchorMath.Alignment.END), 0.0001f);
    }

    @Test
    void clampsOversizedElementsInsideTheAvailableScreen() {
        assertEquals(0.0f, HudAnchorMath.anchoredPosition(
                320.0f, 500.0f, 0.5f, 0.0f, HudAnchorMath.Alignment.CENTER), 0.0001f);
    }

    @Test
    void rejectsUnknownAlignmentFromConfig() {
        assertEquals(HudAnchorMath.Alignment.NONE,
                HudAnchorMath.Alignment.fromConfig("BROKEN"));
    }

    @Test
    void selectsGrowthDirectionFromTheHudScreenZone() {
        assertEquals(HudAnchorMath.Alignment.START,
                HudAnchorMath.alignmentForScreenZone(200.0f, 1200.0f));
        assertEquals(HudAnchorMath.Alignment.CENTER,
                HudAnchorMath.alignmentForScreenZone(600.0f, 1200.0f));
        assertEquals(HudAnchorMath.Alignment.END,
                HudAnchorMath.alignmentForScreenZone(1000.0f, 1200.0f));
    }
}
