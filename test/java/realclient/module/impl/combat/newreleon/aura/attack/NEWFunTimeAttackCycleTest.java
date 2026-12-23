package realclient.module.impl.combat.newreleon.aura.attack;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

final class NEWFunTimeAttackCycleTest {
    private final NEWFunTimeAttackCycle cycle = new NEWFunTimeAttackCycle();

    @Test
    void incompleteDonorCycleNeverOpensTheLatch() {
        observe(1, 10L, false, false, false, false, true);

        assertEquals(NEWFunTimeAttackCycle.Phase.CHARGING, cycle.getPhase());
        assertFalse(cycle.allowsAttack(false, false, false));
    }

    @Test
    void completedDonorCycleWithoutJumpOpensOrdinaryWindow() {
        observe(1, 10L, true, false, false, false, true);

        assertEquals(NEWFunTimeAttackCycle.Phase.READY, cycle.getPhase());
        assertTrue(cycle.allowsAttack(true, false, false));
    }

    @Test
    void jumpAfterCompletedDonorCycleWaitsThroughAscentForRealCritical() {
        observe(1, 10L, true, true, false, false, true);
        assertEquals(NEWFunTimeAttackCycle.Phase.WAITING_FOR_CRITICAL, cycle.getPhase());
        assertFalse(cycle.allowsAttack(true, false, false));

        observe(1, 11L, true, true, false, false, false);
        assertFalse(cycle.allowsAttack(true, false, false));

        observe(1, 12L, true, true, true, false, false);
        assertEquals(NEWFunTimeAttackCycle.Phase.READY, cycle.getPhase());
        assertTrue(cycle.allowsAttack(true, true, false));
    }

    @Test
    void consumedCycleCannotAttackTwiceBeforeDonorCycleRestarts() {
        observe(1, 10L, true, false, false, false, true);
        cycle.consume();

        observe(1, 11L, true, false, false, false, true);
        assertEquals(NEWFunTimeAttackCycle.Phase.CONSUMED, cycle.getPhase());
        assertFalse(cycle.allowsAttack(true, false, false));

        observe(1, 12L, false, false, false, false, true);
        observe(1, 13L, true, false, false, false, true);
        assertTrue(cycle.allowsAttack(true, false, false));
    }

    @Test
    void targetChangeRestartsObservationAgainstSharedCooldown() {
        observe(1, 10L, true, false, false, false, true);
        cycle.consume();

        observe(2, 11L, false, false, false, false, true);
        assertEquals(NEWFunTimeAttackCycle.Phase.CHARGING, cycle.getPhase());
        assertFalse(cycle.allowsAttack(false, false, false));
    }

    @Test
    void impossibleCriticalDoesNotDeadlockTheCycle() {
        observe(1, 10L, true, true, false, true, false);

        assertEquals(NEWFunTimeAttackCycle.Phase.READY, cycle.getPhase());
        assertTrue(cycle.allowsAttack(true, false, true));
    }

    @Test
    void predictionCanPrepareButCannotMutateTheCurrentCycle() {
        observe(1, 10L, false, false, false, false, true);

        assertTrue(cycle.allowsPredictedAttack(true, false, false, false));
        assertFalse(cycle.allowsPredictedAttack(true, true, false, false));
        assertEquals(NEWFunTimeAttackCycle.Phase.CHARGING, cycle.getPhase());
        assertFalse(cycle.allowsAttack(false, false, false));
    }

    @Test
    void sameTickCriticalAuthorizationIsStillConsumedExactlyOnce() {
        observe(1, 10L, true, true, false, false, false);

        assertTrue(cycle.allowsAttack(true, true, false));
        cycle.consume();

        assertEquals(NEWFunTimeAttackCycle.Phase.CONSUMED, cycle.getPhase());
        assertFalse(cycle.allowsAttack(true, true, false));
    }

    private void observe(int targetId, long tick, boolean donorCycleReady,
                         boolean jumpPriority, boolean realCritical,
                         boolean criticalImpossible, boolean onGround) {
        cycle.observe(targetId, tick, donorCycleReady, jumpPriority,
                realCritical, criticalImpossible, onGround);
    }
}
