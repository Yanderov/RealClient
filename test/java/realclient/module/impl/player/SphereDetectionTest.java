package realclient.module.impl.player;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class SphereDetectionTest {
    @Test
    void iceByRussianName() {
        assertTrue(SphereHelper.matchesSphere("Шар Льда", "", "", true, true));
        assertFalse(SphereHelper.matchesSphere("Шар Льда", "", "", true, false));
    }

    @Test
    void bloodByRussianName() {
        assertTrue(SphereHelper.matchesSphere("Шар Крови", "", "", true, false));
        assertFalse(SphereHelper.matchesSphere("Шар Крови", "", "", true, true));
    }

    @Test
    void byDonorNbt() {
        assertTrue(SphereHelper.matchesSphere("Steve", "sphere-ice", "", true, true));
        assertTrue(SphereHelper.matchesSphere("Steve", "sphere-blood", "", true, false));
    }

    @Test
    void byLoreEffectLine() {
        assertTrue(SphereHelper.matchesSphere("Steve", "", "В радиусе 8 блоков Заморозка (00:04)", true, true));
        assertTrue(SphereHelper.matchesSphere("Steve", "", "Моментальный урон 2. Игнорирует броню", true, false));
    }

    @Test
    void plainItemsDoNotMatch() {
        assertFalse(SphereHelper.matchesSphere("Diamond Sword", "", "", false, true));
        assertFalse(SphereHelper.matchesSphere("Steve", "", "", true, true));
    }

    @Test
    void colorCodesAndSpacingDoNotBreakMatch() {
        assertTrue(SphereHelper.matchesSphere("§bШар §aЛьда", "", "", true, true));
    }
}
