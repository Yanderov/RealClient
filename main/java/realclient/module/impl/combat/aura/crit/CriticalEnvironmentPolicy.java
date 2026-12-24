package realclient.module.impl.combat.aura.crit;

final class CriticalEnvironmentPolicy {
    private CriticalEnvironmentPolicy() {
    }

    static boolean canCriticalHit(boolean levitation, boolean blindness,
                                  boolean waterAtEyes, boolean lavaAtEyes,
                                  boolean flying, boolean gliding,
                                  boolean climbing, boolean riding) {
        return !levitation && !blindness && !waterAtEyes && !lavaAtEyes
                && !flying && !gliding && !climbing && !riding;
    }

    static boolean isCriticalState(boolean canCriticalHit, double fallDistance, boolean onGround) {
        return canCriticalHit && fallDistance > 0.0F && !onGround;
    }
}
