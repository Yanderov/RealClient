package realclient.module.impl.combat.newreleon.aura.deltacrit;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DeltaCriticalEnvironmentPolicyTest {
    @Test
    void everyDeltaEnvironmentBlockerDisablesPhysicalCriticalState() {
        assertTrue(can(false, false, false, false, false, false, false, false));
        assertFalse(can(true, false, false, false, false, false, false, false));
        assertFalse(can(false, true, false, false, false, false, false, false));
        assertFalse(can(false, false, true, false, false, false, false, false));
        assertFalse(can(false, false, false, true, false, false, false, false));
        assertFalse(can(false, false, false, false, true, false, false, false));
        assertFalse(can(false, false, false, false, false, true, false, false));
        assertFalse(can(false, false, false, false, false, false, true, false));
        assertFalse(can(false, false, false, false, false, false, false, true));
    }

    @Test
    void shortFallIsCriticalOnlyWhileAirborne() {
        assertTrue(DeltaCriticalEnvironmentPolicy.isCriticalState(true, 0.0001F, false));
        assertFalse(DeltaCriticalEnvironmentPolicy.isCriticalState(true, 0.0F, false));
        assertFalse(DeltaCriticalEnvironmentPolicy.isCriticalState(true, 1.0F, true));
        assertFalse(DeltaCriticalEnvironmentPolicy.isCriticalState(false, 1.0F, false));
    }

    private static boolean can(boolean levitation, boolean blindness, boolean water, boolean lava,
                               boolean flying, boolean gliding, boolean climbing, boolean riding) {
        return DeltaCriticalEnvironmentPolicy.canCriticalHit(
                levitation, blindness, water, lava, flying, gliding, climbing, riding);
    }
}
