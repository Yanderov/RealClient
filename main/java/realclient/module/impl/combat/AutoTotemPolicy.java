package realclient.module.impl.combat;

import java.util.function.IntPredicate;

/** Pure decision rules used by AutoTotem and its regression tests. */
final class AutoTotemPolicy {
    private static final int HOTBAR_SCREEN_SLOT_START = 36;
    private static final int HOTBAR_SCREEN_SLOT_END = 44;
    private static final int INVENTORY_SCREEN_SLOT_START = 9;
    private static final int INVENTORY_SCREEN_SLOT_END = 35;

    private AutoTotemPolicy() {
    }

    static float effectiveHealth(float health, float absorption, boolean countAbsorption) {
        return health + (countAbsorption ? Math.max(0.0F, absorption) : 0.0F);
    }

    static boolean healthThresholdReached(float effectiveHealth, float threshold) {
        return effectiveHealth <= threshold;
    }

    static boolean elytraThresholdReached(float effectiveHealth, boolean elytraDangerEnabled,
                                          boolean wearingElytra, float threshold) {
        return elytraDangerEnabled && wearingElytra && effectiveHealth <= threshold;
    }

    static boolean shouldReturnPreviousItem(float effectiveHealth, float maxHealth, float threshold) {
        return effectiveHealth > threshold + 1.0F || effectiveHealth >= maxHealth;
    }

    static int firstUsableTotemSlot(IntPredicate usableSlot) {
        for (int slot = HOTBAR_SCREEN_SLOT_START; slot <= HOTBAR_SCREEN_SLOT_END; slot++) {
            if (usableSlot.test(slot)) {
                return slot;
            }
        }
        for (int slot = INVENTORY_SCREEN_SLOT_START; slot <= INVENTORY_SCREEN_SLOT_END; slot++) {
            if (usableSlot.test(slot)) {
                return slot;
            }
        }
        return -1;
    }

    static boolean shouldWaitForConfirmation(boolean expectedStackPresent, boolean serverUpdatedOffhand,
                                             int playerAge, int confirmationDeadlineAge) {
        return !expectedStackPresent && !serverUpdatedOffhand && playerAge < confirmationDeadlineAge;
    }
}
