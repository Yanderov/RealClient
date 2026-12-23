package realclient.module.impl.combat.newreleon.aura.attack;

import java.util.concurrent.ThreadLocalRandom;
import java.util.random.RandomGenerator;

public final class NEWTriggerAttackTiming {
    private static final int NO_TARGET = Integer.MIN_VALUE;

    private final RandomGenerator random;
    private int targetId = NO_TARGET;
    private long cycleStartedAt;
    private float cooldownThreshold;
    private long naturalDelayMs;
    private int previousBand = -1;
    private int lastBand = -1;
    private Boolean hitChanceResult;
    private long lastTargetChangeAt;

    public NEWTriggerAttackTiming() {
        this(ThreadLocalRandom.current());
    }

    NEWTriggerAttackTiming(RandomGenerator random) {
        this.random = random;
        rollProfile(false, System.currentTimeMillis());
    }

    public void updateTarget(int currentTargetId, long now) {
        if (currentTargetId == targetId) {
            return;
        }
        // Two equally close entities can alternate every tick; re-rolling the profile on
        // every switch would reset the delay forever and TriggerBot would never attack.
        boolean churning = now - lastTargetChangeAt < 120L;
        targetId = currentTargetId;
        lastTargetChangeAt = now;
        hitChanceResult = null;
        if (churning) {
            return;
        }
        previousBand = -1;
        lastBand = -1;
        rollProfile(true, now);
    }

    public void clearTarget() {
        targetId = NO_TARGET;
        cycleStartedAt = 0L;
        hitChanceResult = null;
        previousBand = -1;
        lastBand = -1;
    }

    public boolean isReady(long attackElapsedMs, long now, long futureMs, int configuredDelayMs,
                           float predictedCooldownProgress) {
        if (targetId == NO_TARGET) {
            return false;
        }
        long prediction = Math.max(0L, futureMs);
        long requiredDelay = Math.max(Math.max(0, configuredDelayMs), naturalDelayMs);
        long profileElapsed = Math.max(0L, now - cycleStartedAt) + prediction;
        long clickElapsed = Math.max(0L, attackElapsedMs) + prediction;
        return profileElapsed >= requiredDelay
                && clickElapsed >= requiredDelay
                && predictedCooldownProgress >= cooldownThreshold;
    }

    public boolean consumeHitChance(boolean enabled, float chancePercent) {
        if (!enabled) {
            return true;
        }
        if (hitChanceResult == null) {
            double chance = Math.max(0.0D, Math.min(100.0D, chancePercent));
            hitChanceResult = random.nextDouble(100.0D) < chance;
        }
        return hitChanceResult;
    }

    public void finishAttempt(long now) {
        rollProfile(false, now);
    }

    public void reset() {
        clearTarget();
        rollProfile(false, System.currentTimeMillis());
    }

    float getCooldownThreshold() {
        return cooldownThreshold;
    }

    long getNaturalDelayMs() {
        return naturalDelayMs;
    }

    private void rollProfile(boolean newTarget, long now) {
        int band = chooseBand();
        double triangular = (random.nextDouble() + random.nextDouble()) * 0.5D;
        switch (band) {
            case 0 -> {
                cooldownThreshold = (float) (0.82D + triangular * 0.055D);
                naturalDelayMs = Math.round(triangular * 14.0D);
            }
            case 2 -> {
                cooldownThreshold = (float) (0.94D + triangular * 0.045D);
                naturalDelayMs = 18L + Math.round(triangular * 38.0D);
            }
            default -> {
                cooldownThreshold = (float) (0.875D + triangular * 0.065D);
                naturalDelayMs = 5L + Math.round(triangular * 29.0D);
            }
        }
        if (newTarget) {
            naturalDelayMs += 12L + Math.round(
                    ((random.nextDouble() + random.nextDouble()) * 0.5D) * 38.0D);
        }
        hitChanceResult = null;
        cycleStartedAt = now;
        previousBand = lastBand;
        lastBand = band;
    }

    private int chooseBand() {
        int roll = random.nextInt(100);
        int band = roll < 18 ? 0 : roll < 88 ? 1 : 2;
        if (band == lastBand && band == previousBand) {
            band = band == 1 ? (random.nextBoolean() ? 0 : 2) : 1;
        }
        return band;
    }
}
