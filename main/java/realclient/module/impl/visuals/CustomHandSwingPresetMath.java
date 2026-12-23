package realclient.module.impl.visuals;

import net.minecraft.util.math.MathHelper;

final class CustomHandSwingPresetMath {
   private static final float BONK_CONTROL_1_X = 0.40131578F;
   private static final float BONK_CONTROL_1_Y = 0.46456695F;
   private static final float BONK_CONTROL_2_X = 0.0F;
   private static final float BONK_CONTROL_2_Y = 1.2440945F;
   private static final float ROTATE_360_CONTROL_1_X = 0.43421054F;
   private static final float ROTATE_360_CONTROL_1_Y = 0.38582677F;
   private static final float ROTATE_360_CONTROL_2_X = 0.04605263F;
   private static final float ROTATE_360_CONTROL_2_Y = 1.2677165F;

   private CustomHandSwingPresetMath() {
   }

   static boolean isSourcePreset(String swingType) {
      return "Боньк".equals(swingType) || "Вращение 360°".equals(swingType);
   }

   static float bonkProgress(float swingProgress) {
      float eased = cubicBezier(swingProgress, BONK_CONTROL_1_X, BONK_CONTROL_1_Y, BONK_CONTROL_2_X, BONK_CONTROL_2_Y);
      return MathHelper.sin(MathHelper.sqrt(eased) * (float) Math.PI);
   }

   static float rotate360Progress(float swingProgress) {
      return cubicBezier(
              swingProgress,
              ROTATE_360_CONTROL_1_X,
              ROTATE_360_CONTROL_1_Y,
              ROTATE_360_CONTROL_2_X,
              ROTATE_360_CONTROL_2_Y
      );
   }

   private static float cubicBezier(float progress, float control1X, float control1Y, float control2X, float control2Y) {
      float target = MathHelper.clamp(progress, 0.0F, 1.0F);
      if (target == 0.0F || target == 1.0F) {
         return target;
      }
      float parameter = target;

      for (int iteration = 0; iteration < 8; iteration++) {
         float x = bezier(parameter, control1X, control2X);
         float derivative = bezierDerivative(parameter, control1X, control2X);
         if (Math.abs(x - target) < 1.0E-5F || Math.abs(derivative) < 1.0E-6F) {
            break;
         }
         parameter = MathHelper.clamp(parameter - (x - target) / derivative, 0.0F, 1.0F);
      }

      return bezier(parameter, control1Y, control2Y);
   }

   private static float bezier(float parameter, float control1, float control2) {
      float inverse = 1.0F - parameter;
      return 3.0F * inverse * inverse * parameter * control1
              + 3.0F * inverse * parameter * parameter * control2
              + parameter * parameter * parameter;
   }

   private static float bezierDerivative(float parameter, float control1, float control2) {
      return 3.0F * (
              (1.0F - parameter) * (1.0F - 3.0F * parameter) * control1
                      + (2.0F * parameter - 3.0F * parameter * parameter) * control2
      ) + 3.0F * parameter * parameter;
   }
}
