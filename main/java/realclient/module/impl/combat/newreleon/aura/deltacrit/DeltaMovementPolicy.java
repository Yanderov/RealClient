package realclient.module.impl.combat.newreleon.aura.deltacrit;

import net.minecraft.util.math.MathHelper;

/** Exact boolean-input equivalent of Delta MoveUtil's movement correction search. */
public final class DeltaMovementPolicy {
    private DeltaMovementPolicy() {
    }

    public static Direction correct(float forward, float strafe, float sourceYaw, float playerYaw) {
        if (forward == 0.0F && strafe == 0.0F) {
            return new Direction(0.0F, 0.0F);
        }
        double wanted = MathHelper.wrapDegrees(Math.toDegrees(direction(sourceYaw, forward, strafe)));
        float bestForward = 0.0F;
        float bestStrafe = 0.0F;
        float bestDifference = Float.MAX_VALUE;
        for (float candidateForward = -1.0F; candidateForward <= 1.0F; candidateForward += 1.0F) {
            for (float candidateStrafe = -1.0F; candidateStrafe <= 1.0F; candidateStrafe += 1.0F) {
                if (candidateForward == 0.0F && candidateStrafe == 0.0F) continue;
                double predicted = MathHelper.wrapDegrees(Math.toDegrees(
                        direction(playerYaw, candidateForward, candidateStrafe)));
                float difference = (float) Math.abs(wanted - predicted);
                if (difference < bestDifference) {
                    bestDifference = difference;
                    bestForward = candidateForward;
                    bestStrafe = candidateStrafe;
                }
            }
        }
        return new Direction(bestForward, bestStrafe);
    }

    private static double direction(float rotationYaw, double forward, double strafe) {
        float yaw = forward < 0.0D ? rotationYaw + 180.0F : rotationYaw;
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
        return Math.toRadians(yaw + offset);
    }

    public record Direction(float forward, float strafe) {
    }
}
