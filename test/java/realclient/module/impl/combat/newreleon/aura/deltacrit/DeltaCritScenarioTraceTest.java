package realclient.module.impl.combat.newreleon.aura.deltacrit;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Executable decision traces for the donor branches listed in the port specification. */
class DeltaCritScenarioTraceTest {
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
        assertFalse(DeltaCriticalEnvironmentPolicy.canCriticalHit(
                false, false, true, false, false, false, false, false));
        assertFalse(DeltaCriticalEnvironmentPolicy.canCriticalHit(
                false, false, false, true, false, false, false, false));
        assertFalse(DeltaCriticalEnvironmentPolicy.canCriticalHit(
                false, false, false, false, false, true, false, false));
        assertFalse(DeltaCriticalEnvironmentPolicy.canCriticalHit(
                false, false, false, false, false, false, true, false));
    }

    @Test
    void itemUseAndMaceBranchesRemainIndependent() {
        assertTrue(DeltaCritTimingPolicy.itemUseBlocked(true, true, 1, 8));
        assertFalse(DeltaCritTimingPolicy.itemUseBlocked(true, true, 1, 7));
        assertTrue(DeltaCritTimingPolicy.cooldownReady(
                true, 0.0F, false, false, 0.0F, 0));
        assertFalse(DeltaCritTimingPolicy.cooldownReady(
                false, 0.0F, true, false, 0.899F, 100));
        assertTrue(DeltaCritTimingPolicy.cooldownReady(
                false, 0.0F, true, false, 0.9F, 0));
    }

    private static boolean decidesAttack(boolean criticalPossible, float fallDistance,
                                         boolean onGround, boolean jumpPressed,
                                         boolean adaptive, boolean macePrepared,
                                         boolean holdingMace, float cooldown, int ticks) {
        boolean ready = DeltaCritTimingPolicy.cooldownReady(
                macePrepared, fallDistance, holdingMace, false, cooldown, ticks);
        boolean actualCritical = DeltaCriticalEnvironmentPolicy.isCriticalState(
                criticalPossible, fallDistance, onGround);
        return ready && DeltaCritTimingPolicy.criticalPermission(
                actualCritical, adaptive, onGround, jumpPressed, criticalPossible);
    }
}
