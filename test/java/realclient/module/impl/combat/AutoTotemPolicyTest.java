package realclient.module.impl.combat;

import java.util.Set;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class AutoTotemPolicyTest {
    @Test
    void absorptionOnlyCountsWhenGoldenAppleSettingIsEnabled() {
        assertEquals(10.0F, AutoTotemPolicy.effectiveHealth(8.0F, 2.0F, true));
        assertEquals(8.0F, AutoTotemPolicy.effectiveHealth(8.0F, 2.0F, false));
        assertEquals(8.0F, AutoTotemPolicy.effectiveHealth(8.0F, -2.0F, true));
    }

    @Test
    void dangerThresholdsMatchHealthAndElytraRules() {
        assertTrue(AutoTotemPolicy.healthThresholdReached(16.0F, 16.0F));
        assertFalse(AutoTotemPolicy.healthThresholdReached(16.5F, 16.0F));
        assertFalse(AutoTotemPolicy.elytraThresholdReached(9.0F, false, true, 10.0F));
        assertFalse(AutoTotemPolicy.elytraThresholdReached(9.0F, true, false, 10.0F));
        assertTrue(AutoTotemPolicy.elytraThresholdReached(10.0F, true, true, 10.0F));
    }

    @Test
    void totemSearchUsesHotbarBeforeMainInventory() {
        assertEquals(38, AutoTotemPolicy.firstUsableTotemSlot(Set.of(12, 38, 42)::contains));
        assertEquals(12, AutoTotemPolicy.firstUsableTotemSlot(Set.of(12, 18)::contains));
        assertEquals(-1, AutoTotemPolicy.firstUsableTotemSlot(slot -> false));
    }

    @Test
    void previousOffhandItemReturnsOnlyAfterSafetyThreshold() {
        assertFalse(AutoTotemPolicy.shouldReturnPreviousItem(17.0F, 20.0F, 16.0F));
        assertTrue(AutoTotemPolicy.shouldReturnPreviousItem(17.5F, 20.0F, 16.0F));
        assertTrue(AutoTotemPolicy.shouldReturnPreviousItem(20.0F, 20.0F, 16.0F));
    }

    @Test
    void swapWaitsForConfirmationAndDoesNotRetryEarly() {
        assertTrue(AutoTotemPolicy.shouldWaitForConfirmation(false, false, 100, 120));
        assertFalse(AutoTotemPolicy.shouldWaitForConfirmation(true, false, 100, 120));
        assertFalse(AutoTotemPolicy.shouldWaitForConfirmation(false, true, 100, 120));
        assertFalse(AutoTotemPolicy.shouldWaitForConfirmation(false, false, 120, 120));
    }
}
