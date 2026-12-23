package realclient.module.impl.combat.newreleon.aura.deltacrit;

final class DeltaCritTimingPolicy {
    private DeltaCritTimingPolicy() {
    }

    static boolean cooldownReady(boolean macePrepared, double fallDistance, boolean holdingMace,
                                 boolean itemCoolingDown, float attackCooldown, int ticksSinceAttack) {
        if (macePrepared) {
            return !itemCoolingDown;
        }
        if (fallDistance > 1.5F) {
            return !itemCoolingDown && ticksSinceAttack > 3;
        }
        if (holdingMace) {
            return !itemCoolingDown && attackCooldown >= 0.9F;
        }
        return attackCooldown >= 0.9F && ticksSinceAttack >= 10;
    }

    static boolean criticalPermission(boolean actualCritical, boolean adaptiveHits,
                                      boolean onGround, boolean jumpPressed,
                                      boolean criticalPossible) {
        return actualCritical || adaptiveHits && onGround && !jumpPressed || !criticalPossible;
    }

    static boolean preparationReady(boolean checksBlocked, int ticksSinceAttack,
                                    boolean targetWithinThree, float attackCooldown,
                                    boolean openPredictedFeetSpace) {
        return !checksBlocked
                && ticksSinceAttack >= 7
                && targetWithinThree
                && attackCooldown > 0.7F
                && openPredictedFeetSpace;
    }

    static boolean itemUseBlocked(boolean enabled, boolean usingItem, int useTimeLeft,
                                  int ticksSinceAttack) {
        return enabled && usingItem && useTimeLeft > 0 && ticksSinceAttack >= 8;
    }
}
