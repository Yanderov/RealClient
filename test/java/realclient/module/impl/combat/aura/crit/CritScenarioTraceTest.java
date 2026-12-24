package realclient.module.impl.combat.aura.crit;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Executable decision traces for the donor branches listed in the port specification. */
class CritScenarioTraceTest {
    @Test
    void fallingShortJumpAndLargeFallUseTheDonorThresholds() {
        assertTrue(decidesAttack(true, 0.01F, false, true,
                false, false, false, 0.9F, 10));
        assertFalse(decidesAttack(true, 0.0F, false, true,
                false, false, false, 0.9F, 10));
        assertFalse(decidesAttack(true, 1.5001F, false, true,
                false, false, false, 0.0F, 3));
        assertTrue(decidesAttack(true, 1.5001F, false, true,
                false, false, false, 0.0F, 4));
    }

    @Test
    void adaptiveGroundHitOnlyAppliesWithoutHeldJump() {
        assertTrue(decidesAttack(true, 0.0F, true, false,
                true, false, false, 0.9F, 10));
        assertFalse(decidesAttack(true, 0.0F, true, true,
                true, false, false, 0.9F, 10));
    }

    @Test
    void impossibleCriticalEnvironmentsFallBackToAnOrdinaryHit() {
        assertTrue(decidesAttack(false, 0.0F, true, true,
                false, false, false, 0.9F, 10));
        assertFalse(CriticalEnvironmentPolicy.canCriticalHit(
                false, false, true, false, false, false, false, false));
        assertFalse(CriticalEnvironmentPolicy.canCriticalHit(
                false, false, false, true, false, false, false, false));
        assertFalse(CriticalEnvironmentPolicy.canCriticalHit(
                false, false, false, false, false, true, false, false));
        assertFalse(CriticalEnvironmentPolicy.canCriticalHit(
                false, false, false, false, false, false, true, false));
    }

    @Test
    void itemUseAndMaceBranchesRemainIndependent() {
        assertTrue(CritTimingPolicy.itemUseBlocked(true, true, 1, 8));
        assertFalse(CritTimingPolicy.itemUseBlocked(true, true, 1, 7));
        assertTrue(CritTimingPolicy.cooldownReady(
                true, 0.0F, false, false, 0.0F, 0));
        assertFalse(CritTimingPolicy.cooldownReady(
                false, 0.0F, true, false, 0.899F, 100));
        assertTrue(CritTimingPolicy.cooldownReady(
                false, 0.0F, true, false, 0.9F, 0));
    }

    private static boolean decidesAttack(boolean criticalPossible, float fallDistance,
                                         boolean onGround, boolean jumpPressed,
                                         boolean adaptive, boolean macePrepared,
                                         boolean holdingMace, float cooldown, int ticks) {
        boolean ready = CritTimingPolicy.cooldownReady(
                macePrepared, fallDistance, holdingMace, false, cooldown, ticks);
        boolean actualCritical = CriticalEnvironmentPolicy.isCriticalState(
                criticalPossible, fallDistance, onGround);
        return ready && CritTimingPolicy.criticalPermission(
                actualCritical, adaptive, onGround, jumpPressed, criticalPossible);
    }
}
