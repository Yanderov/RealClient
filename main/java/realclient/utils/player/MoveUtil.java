package realclient.utils.player;

import lombok.Generated;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.MathHelper;
import realclient.event.player.EventInput;
import realclient.utils.other.IMinecraft;
import realclient.utils.rotation.impl.FreeLookUtil;

@Environment(EnvType.CLIENT)
public final class MoveUtil implements IMinecraft {

   public static double direction(float rotationYaw, float moveForward, float moveStrafing) {
      if (moveForward < 0.0F) {
         rotationYaw += 180.0F;
      }

      float forward = 1.0F;
      if (moveForward < 0.0F) {
         forward = -0.5F;
      } else if (moveForward > 0.0F) {
         forward = 0.5F;
      }

      if (moveStrafing > 0.0F) {
         rotationYaw -= 90.0F * forward;
      }

      if (moveStrafing < 0.0F) {
         rotationYaw += 90.0F * forward;
      }

      return Math.toRadians(rotationYaw);
   }

   public static boolean isMoving() {
      if (mc.player == null || mc.player.input == null) return false;
      net.minecraft.util.math.Vec2f move = mc.player.input.getMovementInput();
      return move.x != 0.0F || move.y != 0.0F;
   }

   public static double[] calculateDirection(double distance) {
      float[] movement = getMovementFromKeys();
      return calculateDirection(movement[0], movement[1], distance);
   }

    public static double[] calculateDirection(float forward, float sideways, double distance) {
      float yaw = getMovementYaw();
      if (forward != 0.0F) {
         if (sideways > 0.0F) {
            yaw += forward > 0.0F ? -45.0F : 45.0F;
         } else if (sideways < 0.0F) {
            yaw += forward > 0.0F ? 45.0F : -45.0F;
         }

         sideways = 0.0F;
         forward = forward > 0.0F ? 1.0F : -1.0F;
      }

      double sinYaw = Math.sin(Math.toRadians(yaw + 90.0F));
      double cosYaw = Math.cos(Math.toRadians(yaw + 90.0F));
      double xMovement = forward * distance * cosYaw + sideways * distance * sinYaw;
      double zMovement = forward * distance * sinYaw - sideways * distance * cosYaw;
      return new double[]{xMovement, zMovement};
   }

   public static void fixMovement(EventInput event, float cameraYaw) {
      fixMovement(event, cameraYaw, mc.player.getYaw());
   }

   public static void fixMovement(EventInput event, float intentYaw, float applyYaw) {
      MovementCorrectionMath.MovementInput corrected =
              MovementCorrectionMath.remap(
                      intentYaw,
                      applyYaw,
                      event.getForward(),
                      event.getStrafe());
      event.setForward(corrected.forward());
      event.setStrafe(corrected.strafe());
   }

   public static float[] getMovementFromKeys() {
      float forward = 0.0F;
      float strafe = 0.0F;
      if (mc.options.forwardKey.isPressed()) {
         forward++;
      }
      if (mc.options.backKey.isPressed()) {
         forward--;
      }
      if (mc.options.leftKey.isPressed()) {
         strafe++;
      }
      if (mc.options.rightKey.isPressed()) {
         strafe--;
      }
      return new float[]{forward, strafe};
   }

   public static void targetMovement(
           EventInput event,
           Vec3d position) {
      if (mc.player == null || position == null) {
         return;
      }
      Vec3d direction = position.subtract(mc.player.getEyePos());
      if (direction.lengthSquared() <= 1.0E-8D) {
         return;
      }
      float targetYaw = (float) MathHelper.wrapDegrees(
              Math.toDegrees(Math.atan2(direction.z, direction.x))
                      - 90.0D);
      fixMovement(event, targetYaw, mc.player.getYaw());
   }

    public static float getdir() {
      float[] movement = getMovementFromKeys();
      float forward = movement[0];
      float strafe = movement[1];
      if (forward == 0.0F && strafe == 0.0F) return -1.0F;
      return (float) Math.toDegrees(direction(getMovementYaw(), forward, strafe));
   }

   public static float getMovementYaw() {
      if (mc.player == null) {
         return 0.0F;
      }
      return FreeLookUtil.active
              ? FreeLookUtil.freeYaw
              : mc.player.getYaw();
   }

   @Generated
   private MoveUtil() {
      throw new UnsupportedOperationException("This is a utility class and cannot be instantiated");
   }
}
