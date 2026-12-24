package realclient.module.impl.combat.aura.crit;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CriticalEnvironmentPolicyTest {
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
        assertTrue(CriticalEnvironmentPolicy.isCriticalState(true, 0.0001F, false));
        assertFalse(CriticalEnvironmentPolicy.isCriticalState(true, 0.0F, false));
        assertFalse(CriticalEnvironmentPolicy.isCriticalState(true, 1.0F, true));
        assertFalse(CriticalEnvironmentPolicy.isCriticalState(false, 1.0F, false));
    }

    private static boolean can(boolean levitation, boolean blindness, boolean water, boolean lava,
                               boolean flying, boolean gliding, boolean climbing, boolean riding) {
        return CriticalEnvironmentPolicy.canCriticalHit(
                levitation, blindness, water, lava, flying, gliding, climbing, riding);
    }
}
