package realclient.module.impl.combat.aura.crit;

/** Executes Delta's observable sprint/attack/swing order without owning any state. */
final class AttackSequence {
    private AttackSequence() {
    }

    static void execute(boolean stopSprint,
                        Runnable clearLastSprinting,
                        Runnable clearLocalSprinting,
                        Runnable sendStopSprinting,
                        Runnable attack,
                        Runnable swing) {
        if (stopSprint) {
            clearLastSprinting.run();
            clearLocalSprinting.run();
            sendStopSprinting.run();
        }
        attack.run();
        swing.run();
    }
}
