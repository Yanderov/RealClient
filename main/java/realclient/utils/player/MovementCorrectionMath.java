package realclient.utils.player;

public final class MovementCorrectionMath {
    private MovementCorrectionMath() {
    }

    public static MovementInput remap(
            float intentYaw,
            float appliedYaw,
            float forward,
            float strafe) {
        if (forward == 0.0F && strafe == 0.0F) {
            return new MovementInput(0.0F, 0.0F);
        }

        double targetAngle = wrapDegrees(
                Math.toDegrees(direction(intentYaw, forward, strafe)));
        float bestForward = 0.0F;
        float bestStrafe = 0.0F;
        double smallestDifference = Double.MAX_VALUE;

        for (float testForward = -1.0F;
             testForward <= 1.0F;
             testForward += 1.0F) {
            for (float testStrafe = -1.0F;
                 testStrafe <= 1.0F;
                 testStrafe += 1.0F) {
                if (testForward == 0.0F && testStrafe == 0.0F) {
                    continue;
                }

                double testAngle = wrapDegrees(
                        Math.toDegrees(direction(
                                appliedYaw, testForward, testStrafe)));
                double difference = angularDistance(
                        targetAngle, testAngle);
                if (difference < smallestDifference) {
                    smallestDifference = difference;
                    bestForward = testForward;
                    bestStrafe = testStrafe;
                }
            }
        }

        return new MovementInput(bestForward, bestStrafe);
    }

    static double angularDistance(double first, double second) {
        return Math.abs(wrapDegrees(first - second));
    }

    static double wrapDegrees(double degrees) {
        double wrapped = degrees % 360.0D;
        if (wrapped >= 180.0D) {
            wrapped -= 360.0D;
        }
        if (wrapped < -180.0D) {
            wrapped += 360.0D;
        }
        return wrapped;
    }

    private static double direction(
            float yaw,
            float forward,
            float strafe) {
        if (forward < 0.0F) {
            yaw += 180.0F;
        }

        float forwardFactor = 1.0F;
        if (forward < 0.0F) {
            forwardFactor = -0.5F;
        } else if (forward > 0.0F) {
            forwardFactor = 0.5F;
        }

        if (strafe > 0.0F) {
            yaw -= 90.0F * forwardFactor;
        }
        if (strafe < 0.0F) {
            yaw += 90.0F * forwardFactor;
        }
        return Math.toRadians(yaw);
    }

    public record MovementInput(float forward, float strafe) {
    }
}
