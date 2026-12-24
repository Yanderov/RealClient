package realclient.module.impl.combat.aura.crit;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CritTimingPolicyTest {
    @Test
    void normalWeaponRequiresDeltaPointNineAndTenTicks() {
        assertFalse(CritTimingPolicy.cooldownReady(false, 0.0F, false, false, 0.899F, 10));
        assertFalse(CritTimingPolicy.cooldownReady(false, 0.0F, false, false, 0.9F, 9));
        assertTrue(CritTimingPolicy.cooldownReady(false, 0.0F, false, false, 0.9F, 10));
    }

    @Test
    void longFallUsesDeltaFastPathAfterThreeTicks() {
        assertFalse(CritTimingPolicy.cooldownReady(false, 1.5001F, false, false, 0.0F, 3));
        assertTrue(CritTimingPolicy.cooldownReady(false, 1.5001F, false, false, 0.0F, 4));
        assertFalse(CritTimingPolicy.cooldownReady(false, 1.5001F, false, true, 1.0F, 20));
    }

    @Test
    void maceAndPreparedMaceFollowTheirIndependentDeltaBranches() {
        assertFalse(CritTimingPolicy.cooldownReady(false, 0.0F, true, false, 0.899F, 100));
        assertTrue(CritTimingPolicy.cooldownReady(false, 0.0F, true, false, 0.9F, 0));
        assertTrue(CritTimingPolicy.cooldownReady(true, 0.0F, false, false, 0.0F, 0));
    }

    @Test
    void adaptiveAndImpossibleCriticalFallbacksMatchDelta() {
        assertTrue(CritTimingPolicy.criticalPermission(true, false, false, true, true));
        assertTrue(CritTimingPolicy.criticalPermission(false, true, true, false, true));
        assertFalse(CritTimingPolicy.criticalPermission(false, true, true, true, true));
        assertTrue(CritTimingPolicy.criticalPermission(false, false, false, true, false));
    }

    @Test
    void preparationUsesStrictPointSevenAndSevenTicks() {
        assertFalse(CritTimingPolicy.preparationReady(false, 6, true, 1.0F, true));
        assertFalse(CritTimingPolicy.preparationReady(false, 7, true, 0.7F, true));
        assertTrue(CritTimingPolicy.preparationReady(false, 7, true, 0.7001F, true));
        assertFalse(CritTimingPolicy.preparationReady(true, 20, true, 1.0F, true));
    }

    @Test
    void itemUseStartsBlockingAtEightAndOnlyClampsThatBranch() {
        assertFalse(CritTimingPolicy.itemUseBlocked(true, true, 1, 7));
        assertTrue(CritTimingPolicy.itemUseBlocked(true, true, 1, 8));
        assertFalse(CritTimingPolicy.itemUseBlocked(false, true, 1, 20));
        assertFalse(CritTimingPolicy.itemUseBlocked(true, false, 1, 20));
        assertFalse(CritTimingPolicy.itemUseBlocked(true, true, 0, 20));
    }
}
