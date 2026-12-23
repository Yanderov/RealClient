package realclient.zenith;

import java.util.Objects;
import lombok.Generated;
import net.minecraft.entity.Entity;
import net.minecraft.util.PlayerInput;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

public final class MovementUtil implements MinecraftAccess {
    public static boolean check() {
        return MovementInputFix.getMovementInput(mc.player.input) != 0.0F
            || MovementInputFix.computeValue(mc.player.input) != 0.0F
            || mc.player.input.playerInput.jump();
    }

    public static double[] getMovementInput(double value, float yaw) {
        float movementInput = MovementInputFix.getMovementInput(mc.player.input);
        float value2 = MovementInputFix.computeValue(mc.player.input);
        if (movementInput != 0.0F) {
            if (value2 > 0.0F) {
                yaw += movementInput > 0.0F ? -25.0F : 45.0F;
            } else if (value2 < 0.0F) {
                yaw += movementInput > 0.0F ? 25.0F : -25.0F;
            }

            value2 = 0.0F;
            movementInput = movementInput > 0.0F ? 1.0F : -1.0F;
        }

        double value3 = Math.sin(Math.toRadians(yaw + 90.0F));
        double value4 = Math.cos(Math.toRadians(yaw + 90.0F));
        double value5 = movementInput * value * value4 + value2 * value * value3;
        double value6 = movementInput * value * value3 - value2 * value * value4;
        return new double[]{value5, value6};
    }

    public static double[] computeValues(double value, float value2, Vec3d vec, double value3) {
        float movementInput = MovementInputFix.getMovementInput(mc.player.input);
        float value4 = MovementInputFix.computeValue(mc.player.input);
        double x = vec.x;
        double z = vec.z;
        if (value3 < 1.0E-8) {
            return new double[]{0.0, 0.0};
        } else {
            if (movementInput != 0.0F) {
                if (value4 > 0.0F) {
                    value2 += movementInput > 0.0F ? -45.0F : 45.0F;
                } else if (value4 < 0.0F) {
                    value2 += movementInput > 0.0F ? 45.0F : -45.0F;
                }

                value4 = 0.0F;
                movementInput = movementInput > 0.0F ? 1.0F : -1.0F;
            }

            double value5 = Math.sin(Math.toRadians(value2 + 90.0F));
            double value6 = Math.cos(Math.toRadians(value2 + 90.0F));
            double value7 = movementInput * value * value6 + value4 * value * value5;
            double value8 = movementInput * value * value5 - value4 * value * value6;
            double value9 = x - value7;
            double value10 = z - value8;
            if (Math.signum(x) != Math.signum(value9)) {
                double value11 = Math.abs(x) / (Math.abs(value7) + 1.0E-8);
                value7 *= value11 * 0.9;
            }

            if (Math.signum(z) != Math.signum(value10)) {
                double value12 = Math.abs(z) / (Math.abs(value8) + 1.0E-8);
                value8 *= value12 * 0.9;
            }

            return new double[]{value7, value8, 1.0};
        }
    }

    public static double[] getYaw(double value) {
        return getMovementInput(value, mc.player.getYaw());
    }

    public static void updateYaw(double value) {
        double[] yaw = getYaw(value);
        Objects.requireNonNull(mc.player).setVelocity(yaw[0], mc.player.getVelocity().getY(), yaw[1]);
    }

    public static void handleValue(double value, double y) {
        double[] yaw = getYaw(value);
        Objects.requireNonNull(mc.player).setVelocity(yaw[0], y, yaw[1]);
    }

    public static double computeValue3(Vec3d vec, float degrees) {
        float value = (float)Math.atan2(-vec.x, vec.z);
        double value2 = Math.toRadians(MathHelper.wrapDegrees(degrees));
        return Math.toDegrees(MathHelper.wrapDegrees(value - value2));
    }

    public static PlayerInput forward(PlayerInput playerInput, double value, float value2) {
        boolean forward = playerInput.forward();
        boolean backward = playerInput.backward();
        boolean left = playerInput.left();
        boolean right = playerInput.right();
        if (value >= -90.0F + value2 && value <= 90.0F - value2) {
            forward = true;
        } else if (value < -90.0F - value2 || value > 90.0F + value2) {
            backward = true;
        }

        if (value >= 0.0F + value2 && value <= 180.0F - value2) {
            right = true;
        } else if (value >= -180.0F + value2 && value <= 0.0F - value2) {
            left = true;
        }

        return new PlayerInput(forward, backward, left, right, playerInput.jump(), playerInput.sneak(), playerInput.sprint());
    }

    public static double computeValue2(float angdeg, float movementInput, float value) {
        if (movementInput < 0.0F) {
            angdeg += 180.0F;
        }

        float value2 = 1.0F;
        if (movementInput < 0.0F) {
            value2 = -0.5F;
        }

        if (movementInput > 0.0F) {
            value2 = 0.5F;
        }

        if (value > 0.0F) {
            angdeg -= 90.0F * value2;
        }

        if (value < 0.0F) {
            angdeg += 90.0F * value2;
        }

        return Math.toRadians(angdeg);
    }

    public static PlayerInput computePlayerInput(PlayerInput playerInput, double value) {
        return forward(playerInput, value, 20.0F);
    }

    public static double computeValue(Entity entity) {
        double value = entity.getX() - entity.lastX;
        double value2 = entity.getY() - entity.lastY;
        double value3 = entity.getZ() - entity.lastZ;
        return Math.sqrt(value * value + value3 * value3 + value2 * value2);
    }

    @Generated
    private MovementUtil() {
        throw new UnsupportedOperationException("This is a utility class and cannot be instantiated");
    }
}
