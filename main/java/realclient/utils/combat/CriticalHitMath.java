package realclient.utils.combat;

public final class CriticalHitMath {
    public static final int CRITICAL_LOOKAHEAD_TICKS = 12;
    public static final int SPRINT_PREARM_TICKS = 2;
    private static final long DEFAULT_COOLDOWN_MILLIS = 500L;
    private static final long MINIMUM_COOLDOWN_MILLIS = 150L;
    private static final double FALLING_EPSILON = 1.0E-4D;

    private CriticalHitMath() {
    }

    public enum AttackWindow {
        REAL_CRITICAL,
        ORDINARY_CRITICAL_IMPOSSIBLE,
        ORDINARY_SMART_FALLBACK,
        WAITING_FOR_CRITICAL;

        public boolean allowsAttack() {
            return this != WAITING_FOR_CRITICAL;
        }

        public boolean isRealCritical() {
            return this == REAL_CRITICAL;
        }
    }

    public static boolean isRealFallingWindow(boolean onGround, double verticalVelocity, double fallDistance) {
        return !onGround && verticalVelocity < -FALLING_EPSILON && fallDistance > 0.0F;
    }

    public static boolean isVanillaCriticalState(double fallDistance, boolean onGround,
                                                 boolean climbing, boolean touchingWater,
                                                 boolean blindness, boolean hasVehicle,
                                                 boolean sprinting) {
        return fallDistance > 0.0D
                && !onGround
                && !climbing
                && !touchingWater
                && !blindness
                && !hasVehicle
                && !sprinting;
    }

    public static long cooldownMillis(double attackSpeed, float requiredProgress) {
        if (!Double.isFinite(attackSpeed) || attackSpeed <= 0.0D || !Float.isFinite(requiredProgress)) {
            return DEFAULT_COOLDOWN_MILLIS;
        }
        float boundedProgress = Math.max(0.0F, Math.min(1.0F, requiredProgress));
        long cooldown = (long) Math.ceil(1000.0D / attackSpeed * boundedProgress);
        return Math.max(MINIMUM_COOLDOWN_MILLIS, cooldown);
    }

    public static boolean isVanillaAttackCharged(float actualProgress, float requiredProgress) {
        return Float.isFinite(actualProgress)
                && Float.isFinite(requiredProgress)
                && actualProgress > 0.90F
                && actualProgress >= Math.max(0.0F, Math.min(1.0F, requiredProgress));
    }

    public static long tpsAdjustedCooldown(long baseCooldownMillis, float tps) {
        long safeBase = Math.max(0L, baseCooldownMillis);
        if (!Float.isFinite(tps) || tps >= 20.0F) {
            return safeBase;
        }
        float boundedTps = Math.max(0.1F, tps);
        long adjusted = (long) Math.ceil(safeBase * (20.0D / boundedTps));
        return Math.min(adjusted, 3000L);
    }

    public static int predictFirstFallingTick(boolean onGround, boolean jumpPressed,
                                              double verticalVelocity, double fallDistance,
                                              double jumpVelocity, int maximumTicks) {
        if (isRealFallingWindow(onGround, verticalVelocity, fallDistance)) {
            return 0;
        }
        if (maximumTicks < 1 || !Double.isFinite(verticalVelocity) || !Double.isFinite(jumpVelocity)) {
            return -1;
        }

        double simulatedVelocity = verticalVelocity;
        double simulatedFallDistance = Math.max(0.0D, fallDistance);
        if (onGround) {
            if (!jumpPressed) {
                return -1;
            }
            simulatedVelocity = Math.max(simulatedVelocity, jumpVelocity);
            simulatedFallDistance = 0.0D;
        }

        for (int tick = 1; tick <= maximumTicks; tick++) {
            double movementY = simulatedVelocity;
            if (movementY < 0.0D) {
                simulatedFallDistance += -movementY;
            }
            simulatedVelocity = (simulatedVelocity - 0.08D) * 0.98D;
            if (isRealFallingWindow(false, simulatedVelocity, simulatedFallDistance)) {
                return tick;
            }
        }
        return -1;
    }

    public static boolean shouldOpenAttackWindow(boolean smartCrits, boolean realCriticalNow,
                                                 boolean criticalImpossible, boolean onGround,
                                                 boolean jumpIntent, int predictedFallingTick) {
        return classifyAttackWindow(
                smartCrits, realCriticalNow, criticalImpossible,
                onGround, jumpIntent, predictedFallingTick).allowsAttack();
    }

    public static AttackWindow classifyAttackWindow(
            boolean smartCrits,
            boolean realCriticalNow,
            boolean criticalImpossible,
            boolean onGround,
            boolean jumpIntent,
            int predictedFallingTick) {
        if (realCriticalNow) {
            return AttackWindow.REAL_CRITICAL;
        }
        if (criticalImpossible) {
            return AttackWindow.ORDINARY_CRITICAL_IMPOSSIBLE;
        }
        if (smartCrits && onGround && !jumpIntent && predictedFallingTick < 0) {
            return AttackWindow.ORDINARY_SMART_FALLBACK;
        }
        return AttackWindow.WAITING_FOR_CRITICAL;
    }

}
