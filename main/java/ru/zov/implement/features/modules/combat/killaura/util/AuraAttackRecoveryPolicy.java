package ru.zov.implement.features.modules.combat.killaura.util;

public final class AuraAttackRecoveryPolicy {
    public static boolean shouldSendSprintStop(
            boolean sprintResetRequired,
            boolean serverSprinting) {
        return sprintResetRequired && serverSprinting;
    }

    public static boolean isOrphanedScheduledAction(
            boolean actionScheduled,
            boolean schedulerFinished) {
        return actionScheduled && schedulerFinished;
    }

    private AuraAttackRecoveryPolicy() {
    }
}
