package realclient.module.impl.combat.newreleon.aura.deltacrit;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DeltaCritTimingPolicyTest {
    @Test
    void normalWeaponRequiresDeltaPointNineAndTenTicks() {
        assertFalse(DeltaCritTimingPolicy.cooldownReady(false, 0.0F, false, false, 0.899F, 10));
        assertFalse(DeltaCritTimingPolicy.cooldownReady(false, 0.0F, false, false, 0.9F, 9));
        assertTrue(DeltaCritTimingPolicy.cooldownReady(false, 0.0F, false, false, 0.9F, 10));
    }

    @Test
    void longFallUsesDeltaFastPathAfterThreeTicks() {
        assertFalse(DeltaCritTimingPolicy.cooldownReady(false, 1.5001F, false, false, 0.0F, 3));
        assertTrue(DeltaCritTimingPolicy.cooldownReady(false, 1.5001F, false, false, 0.0F, 4));
        assertFalse(DeltaCritTimingPolicy.cooldownReady(false, 1.5001F, false, true, 1.0F, 20));
    }

    @Test
    void maceAndPreparedMaceFollowTheirIndependentDeltaBranches() {
        assertFalse(DeltaCritTimingPolicy.cooldownReady(false, 0.0F, true, false, 0.899F, 100));
        assertTrue(DeltaCritTimingPolicy.cooldownReady(false, 0.0F, true, false, 0.9F, 0));
        assertTrue(DeltaCritTimingPolicy.cooldownReady(true, 0.0F, false, false, 0.0F, 0));
    }

    @Test
    void adaptiveAndImpossibleCriticalFallbacksMatchDelta() {
        assertTrue(DeltaCritTimingPolicy.criticalPermission(true, false, false, true, true));
        assertTrue(DeltaCritTimingPolicy.criticalPermission(false, true, true, false, true));
        assertFalse(DeltaCritTimingPolicy.criticalPermission(false, true, true, true, true));
        assertTrue(DeltaCritTimingPolicy.criticalPermission(false, false, false, true, false));
    }

    @Test
    void preparationUsesStrictPointSevenAndSevenTicks() {
        assertFalse(DeltaCritTimingPolicy.preparationReady(false, 6, true, 1.0F, true));
        assertFalse(DeltaCritTimingPolicy.preparationReady(false, 7, true, 0.7F, true));
        assertTrue(DeltaCritTimingPolicy.preparationReady(false, 7, true, 0.7001F, true));
        assertFalse(DeltaCritTimingPolicy.preparationReady(true, 20, true, 1.0F, true));
    }

    @Test
    void itemUseStartsBlockingAtEightAndOnlyClampsThatBranch() {
        assertFalse(DeltaCritTimingPolicy.itemUseBlocked(true, true, 1, 7));
        assertTrue(DeltaCritTimingPolicy.itemUseBlocked(true, true, 1, 8));
        assertFalse(DeltaCritTimingPolicy.itemUseBlocked(false, true, 1, 20));
        assertFalse(DeltaCritTimingPolicy.itemUseBlocked(true, false, 1, 20));
        assertFalse(DeltaCritTimingPolicy.itemUseBlocked(true, true, 0, 20));
    }
}
