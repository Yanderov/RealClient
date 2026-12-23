package realclient.utils.player;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class MovementCorrectionMathTest {
    @Test
    void yawSeamUsesTheShortTwoDegreeDistance() {
        MovementCorrectionMath.MovementInput result =
                MovementCorrectionMath.remap(
                        179.0F, -179.0F, 1.0F, 0.0F);

        assertEquals(1.0F, result.forward());
        assertEquals(0.0F, result.strafe());
        assertEquals(
                2.0D,
                MovementCorrectionMath.angularDistance(
                        179.0D, -179.0D),
                1.0E-6D);
    }

    @Test
    void forwardIntentIsRemappedToTheAppliedYaw() {
        MovementCorrectionMath.MovementInput result =
                MovementCorrectionMath.remap(
                        90.0F, 0.0F, 1.0F, 0.0F);

        assertEquals(0.0F, result.forward());
        assertEquals(-1.0F, result.strafe());
    }

    @Test
    void matchingYawKeepsDiagonalInput() {
        MovementCorrectionMath.MovementInput result =
                MovementCorrectionMath.remap(
                        37.0F, 37.0F, 1.0F, 1.0F);

        assertEquals(1.0F, result.forward());
        assertEquals(1.0F, result.strafe());
    }

    @Test
    void idleInputStaysIdle() {
        MovementCorrectionMath.MovementInput result =
                MovementCorrectionMath.remap(
                        120.0F, -45.0F, 0.0F, 0.0F);

        assertEquals(0.0F, result.forward());
        assertEquals(0.0F, result.strafe());
    }

    @Test
    void everyYawPairChoosesAWorldDirectionWithinOneKeySector() {
        float[] values = {-1.0F, 0.0F, 1.0F};
        for (int intentYaw = -180; intentYaw < 180;
             intentYaw += 5) {
            for (int appliedYaw = -180; appliedYaw < 180;
                 appliedYaw += 5) {
                for (float forward : values) {
                    for (float strafe : values) {
                        if (forward == 0.0F && strafe == 0.0F) {
                            continue;
                        }
                        MovementCorrectionMath.MovementInput result =
                                MovementCorrectionMath.remap(
                                        intentYaw,
                                        appliedYaw,
                                        forward,
                                        strafe);
                        double requested = directionDegrees(
                                intentYaw, forward, strafe);
                        double produced = directionDegrees(
                                appliedYaw,
                                result.forward(),
                                result.strafe());
                        double error =
                                MovementCorrectionMath.angularDistance(
                                        requested, produced);

                        assertTrue(
                                error <= 22.500001D,
                                "intent=" + intentYaw
                                        + ", applied=" + appliedYaw
                                        + ", forward=" + forward
                                        + ", strafe=" + strafe
                                        + ", error=" + error);
                    }
                }
            }
        }
    }

    private static double directionDegrees(
            float yaw,
            float forward,
            float strafe) {
        if (forward < 0.0F) {
            yaw += 180.0F;
        }
        float factor = forward < 0.0F
                ? -0.5F
                : forward > 0.0F ? 0.5F : 1.0F;
        if (strafe > 0.0F) {
            yaw -= 90.0F * factor;
        }
        if (strafe < 0.0F) {
            yaw += 90.0F * factor;
        }
        return MovementCorrectionMath.wrapDegrees(yaw);
    }
}
