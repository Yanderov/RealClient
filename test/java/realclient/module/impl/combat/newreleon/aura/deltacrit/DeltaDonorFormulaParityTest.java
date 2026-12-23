package realclient.module.impl.combat.newreleon.aura.deltacrit;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Exhaustive boundary comparison against formulas transcribed independently from donor sources. */
class DeltaDonorFormulaParityTest {
    @Test
    void cooldownBranchesMatchDonorAcrossBoundaries() {
        double[] falls = {0.0D, 1.5D, 1.5001D, 2.0D};
        float[] cooldowns = {0.0F, 0.7F, 0.899F, 0.9F, 1.0F};
        int[] ticks = {0, 3, 4, 7, 9, 10, 20};
        for (boolean prepared : bools()) {
            for (boolean holdingMace : bools()) {
                for (boolean coolingDown : bools()) {
                    for (double fall : falls) {
                        for (float cooldown : cooldowns) {
                            for (int tick : ticks) {
                                assertEquals(donorCooldown(prepared, fall, holdingMace,
                                                coolingDown, cooldown, tick),
                                        DeltaCritTimingPolicy.cooldownReady(prepared, fall, holdingMace,
                                                coolingDown, cooldown, tick));
                            }
                        }
                    }
                }
            }
        }
    }

    @Test
    void criticalPermissionMatchesEveryBooleanCombination() {
        for (boolean actual : bools()) {
            for (boolean adaptive : bools()) {
                for (boolean grounded : bools()) {
                    for (boolean jump : bools()) {
                        for (boolean possible : bools()) {
                            boolean donor = actual || adaptive && grounded && !jump || !possible;
                            assertEquals(donor, DeltaCritTimingPolicy.criticalPermission(
                                    actual, adaptive, grounded, jump, possible));
                        }
                    }
                }
            }
        }
    }

    @Test
    void everyEnvironmentCombinationMatchesDonor() {
        for (int mask = 0; mask < 256; mask++) {
            boolean levitation = bit(mask, 0);
            boolean blindness = bit(mask, 1);
            boolean water = bit(mask, 2);
            boolean lava = bit(mask, 3);
            boolean flying = bit(mask, 4);
            boolean gliding = bit(mask, 5);
            boolean climbing = bit(mask, 6);
            boolean riding = bit(mask, 7);
            boolean donor = !levitation && !blindness && !water && !lava
                    && !flying && !gliding && !climbing && !riding;
            assertEquals(donor, DeltaCriticalEnvironmentPolicy.canCriticalHit(
                    levitation, blindness, water, lava, flying, gliding, climbing, riding));
        }
    }

    @Test
    void preparationAndItemUseBoundariesMatchDonor() {
        float[] cooldowns = {0.0F, 0.7F, 0.7001F, 1.0F};
        int[] ticks = {0, 6, 7, 8, 10};
        for (boolean blocked : bools()) {
            for (boolean inThree : bools()) {
                for (boolean openFeet : bools()) {
                    for (float cooldown : cooldowns) {
                        for (int tick : ticks) {
                            boolean donor = !blocked && tick >= 7 && inThree
                                    && cooldown > 0.7F && openFeet;
                            assertEquals(donor, DeltaCritTimingPolicy.preparationReady(
                                    blocked, tick, inThree, cooldown, openFeet));
                        }
                    }
                }
            }
        }
        for (boolean enabled : bools()) {
            for (boolean using : bools()) {
                for (int left : new int[]{0, 1, 20}) {
                    for (int tick : ticks) {
                        boolean donor = enabled && using && left > 0 && tick >= 8;
                        assertEquals(donor, DeltaCritTimingPolicy.itemUseBlocked(
                                enabled, using, left, tick));
                    }
                }
            }
        }
    }

    @Test
    void movementCorrectionMatchesDonorForEveryDiscreteInputAndYawBoundary() {
        float[] yaws = {-181.0F, -180.0F, -135.0F, -90.0F, -45.0F,
                0.0F, 45.0F, 90.0F, 135.0F, 180.0F, 181.0F, 359.0F};
        for (float sourceYaw : yaws) {
            for (float playerYaw : yaws) {
                for (float forward = -1.0F; forward <= 1.0F; forward += 1.0F) {
                    for (float strafe = -1.0F; strafe <= 1.0F; strafe += 1.0F) {
                        assertEquals(donorMovement(forward, strafe, sourceYaw, playerYaw),
                                DeltaMovementPolicy.correct(
                                        forward, strafe, sourceYaw, playerYaw));
                    }
                }
            }
        }
    }

    private static boolean donorCooldown(boolean prepared, double fallDistance,
                                         boolean holdingMace, boolean coolingDown,
                                         float cooldown, int ticks) {
        if (prepared) return !coolingDown;
        if (fallDistance > 1.5F) return !coolingDown && ticks > 3;
        if (holdingMace) return !coolingDown && cooldown >= 0.9F;
        return cooldown >= 0.9F && ticks >= 10;
    }

    private static DeltaMovementPolicy.Direction donorMovement(
            float forward, float strafe, float sourceYaw, float playerYaw) {
        if (forward == 0.0F && strafe == 0.0F) {
            return new DeltaMovementPolicy.Direction(0.0F, 0.0F);
        }
        double wanted = net.minecraft.util.math.MathHelper.wrapDegrees(
                Math.toDegrees(donorDirection(sourceYaw, forward, strafe)));
        float bestForward = 0.0F;
        float bestStrafe = 0.0F;
        float bestDifference = Float.MAX_VALUE;
        for (float candidateForward = -1.0F; candidateForward <= 1.0F;
             candidateForward += 1.0F) {
            for (float candidateStrafe = -1.0F; candidateStrafe <= 1.0F;
                 candidateStrafe += 1.0F) {
                if (candidateForward == 0.0F && candidateStrafe == 0.0F) continue;
                double predicted = net.minecraft.util.math.MathHelper.wrapDegrees(
                        Math.toDegrees(donorDirection(
                                playerYaw, candidateForward, candidateStrafe)));
                float difference = (float) Math.abs(wanted - predicted);
                if (difference < bestDifference) {
                    bestDifference = difference;
                    bestForward = candidateForward;
                    bestStrafe = candidateStrafe;
                }
            }
        }
        return new DeltaMovementPolicy.Direction(bestForward, bestStrafe);
    }

    private static double donorDirection(float yaw, double forward, double strafe) {
        float adjustedYaw = forward < 0.0D ? yaw + 180.0F : yaw;
        float offset;
        if (strafe > 0.0D) {
            float factor = forward < 0.0D ? -0.5F : forward > 0.0D ? 0.5F : 1.0F;
            offset = -90.0F * factor;
        } else if (strafe < 0.0D) {
            float factor = forward < 0.0D ? -0.5F : forward > 0.0D ? 0.5F : 1.0F;
            offset = 90.0F * factor;
        } else {
            offset = 0.0F;
        }
        return Math.toRadians(adjustedYaw + offset);
    }

    private static boolean[] bools() {
        return new boolean[]{false, true};
    }

    private static boolean bit(int value, int bit) {
        return (value & 1 << bit) != 0;
    }
}
