package realclient.module.impl.combat.newreleon.aura.attack;

final class NEWFunTimeAttackCycle {
    private static final int NO_TARGET = Integer.MIN_VALUE;

    enum Phase {
        CHARGING,
        READY,
        WAITING_FOR_CRITICAL,
        CONSUMED
    }

    private int targetId = NO_TARGET;
    private long lastObservedTick = Long.MIN_VALUE;
    private Phase phase = Phase.CHARGING;

    void observe(int currentTargetId, long tick, boolean donorCycleReady,
                 boolean jumpPriority, boolean realCritical, boolean criticalImpossible,
                 boolean onGround) {
        if (currentTargetId != targetId) {
            targetId = currentTargetId;
            lastObservedTick = Long.MIN_VALUE;
            phase = Phase.CHARGING;
        }
        if (tick == lastObservedTick) {
            return;
        }
        lastObservedTick = tick;

        if (!donorCycleReady) {
            phase = Phase.CHARGING;
            return;
        }
        if (phase == Phase.CONSUMED) {
            return;
        }
        if (realCritical) {
            phase = Phase.READY;
            return;
        }
        if (criticalImpossible) {
            phase = Phase.READY;
            return;
        }
        if (phase == Phase.WAITING_FOR_CRITICAL) {
            if (onGround && !jumpPriority) {
                phase = Phase.READY;
            }
            return;
        }
        phase = jumpPriority ? Phase.WAITING_FOR_CRITICAL : Phase.READY;
    }

    boolean allowsAttack(boolean donorCycleReady, boolean realCritical, boolean criticalImpossible) {
        if (!donorCycleReady || phase == Phase.CHARGING || phase == Phase.CONSUMED) {
            return false;
        }
        return phase == Phase.READY || realCritical || criticalImpossible;
    }

    boolean allowsPredictedAttack(boolean donorCycleReady, boolean jumpPriority,
                                  boolean realCritical, boolean criticalImpossible) {
        if (!donorCycleReady || phase == Phase.CONSUMED) {
            return false;
        }
        if (phase == Phase.READY) {
            return true;
        }
        if (realCritical || criticalImpossible) {
            return true;
        }
        return phase == Phase.CHARGING && !jumpPriority;
    }

    void consume() {
        if (targetId != NO_TARGET) {
            phase = Phase.CONSUMED;
        }
    }

    void reset() {
        targetId = NO_TARGET;
        lastObservedTick = Long.MIN_VALUE;
        phase = Phase.CHARGING;
    }

    Phase getPhase() {
        return phase;
    }
}
