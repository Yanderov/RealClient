package realclient.module.impl.combat.newreleon;

import java.util.Objects;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.PlayerInput;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import realclient.module.impl.combat.newreleon.aura.NEWAngleConnection;

public final class NEWMoveUtil {
    private static final MinecraftClient MC = MinecraftClient.getInstance();

    private NEWMoveUtil() {
    }

    public static double[] calculateDirection(float forward, float sideways, double distance) {
        float yaw = NEWAngleConnection.INSTANCE.getRotation().getYaw();
        if (forward != 0.0F) {
            if (sideways > 0.0F) {
                yaw += forward > 0.0F ? -45.0F : 45.0F;
            } else if (sideways < 0.0F) {
                yaw += forward > 0.0F ? 45.0F : -45.0F;
            }
            sideways = 0.0F;
            forward = forward > 0.0F ? 1.0F : -1.0F;
        }

        double sin = Math.sin(Math.toRadians(yaw + 90.0F));
        double cos = Math.cos(Math.toRadians(yaw + 90.0F));
        double x = forward * distance * cos + sideways * distance * sin;
        double z = forward * distance * sin - sideways * distance * cos;
        return new double[]{x, z};
    }

    public static double getDegreesRelativeToView(Vec3d positionRelativeToPlayer, float yaw) {
        float optimalYaw = (float) Math.atan2(-positionRelativeToPlayer.x, positionRelativeToPlayer.z);
        double currentYaw = Math.toRadians(MathHelper.wrapDegrees(yaw));
        return Math.toDegrees(MathHelper.wrapDegrees((float) (optimalYaw - currentYaw)));
    }

    public static float calculateBodyYaw(float yaw, float prevBodyYaw, double prevX, double prevZ,
                                         double currentX, double currentZ, float handSwingProgress) {
        double motionX = currentX - prevX;
        double motionZ = currentZ - prevZ;
        float motionSquared = (float) (motionX * motionX + motionZ * motionZ);
        float bodyYaw = prevBodyYaw;
        if (motionSquared > 0.0025000002F) {
            float movementYaw = (float) MathHelper.atan2(motionZ, motionX) * (180.0F / (float) Math.PI) - 90.0F;
            float yawDiff = MathHelper.abs(MathHelper.wrapDegrees(yaw) - movementYaw);
            if (95.0F < yawDiff && yawDiff < 265.0F) bodyYaw = movementYaw - 180.0F;
            else bodyYaw = movementYaw;
        }
        if (MC.player != null && MC.player.handSwingProgress - 0.2F > 0.0F) bodyYaw = yaw;
        float deltaYaw = MathHelper.wrapDegrees(bodyYaw - prevBodyYaw);
        bodyYaw = prevBodyYaw + deltaYaw * 0.3F;
        float yawOffsetDiff = MathHelper.wrapDegrees(yaw - bodyYaw);
        float maxHeadRotation = 52.0F;
        if (Math.abs(yawOffsetDiff) > maxHeadRotation) {
            bodyYaw += yawOffsetDiff - (float) MathHelper.sign(yawOffsetDiff) * maxHeadRotation;
        }
        return bodyYaw;
    }

    public static PlayerInput getDirectionalInputForDegrees(PlayerInput input, double degrees, float deadAngle) {
        Objects.requireNonNull(input, "input");
        boolean forward = input.forward();
        boolean backward = input.backward();
        boolean left = input.left();
        boolean right = input.right();
        if (degrees >= -90.0F + deadAngle && degrees <= 90.0F - deadAngle) forward = true;
        else if (degrees < -90.0F - deadAngle || degrees > 90.0F + deadAngle) backward = true;
        if (degrees >= 0.0F + deadAngle && degrees <= 180.0F - deadAngle) right = true;
        else if (degrees >= -180.0F + deadAngle && degrees <= 0.0F - deadAngle) left = true;
        return new PlayerInput(forward, backward, left, right, input.jump(), input.sneak(), input.sprint());
    }

    public static PlayerInput getDirectionalInputForDegrees(PlayerInput input, double degrees) {
        return getDirectionalInputForDegrees(input, degrees, 20.0F);
    }
}
