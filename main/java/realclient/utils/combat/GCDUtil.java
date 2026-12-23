package realclient.utils.combat;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.util.math.MathHelper;
import realclient.utils.other.IMinecraft;

@Environment(EnvType.CLIENT)
public class GCDUtil implements IMinecraft {
   public static float getSensitivity(float rot) {
      return getDeltaMouse(rot) * getGCDValue();
   }

   public static float snapToCameraGCD(float currentYaw, float targetYaw) {
      float gcd = getGCDValue();
      if (gcd <= 0.0F) {
         return targetYaw;
      }
      float delta = MathHelper.wrapDegrees(targetYaw - currentYaw);
      float quantized = Math.round(delta / gcd) * gcd;
      return currentYaw + quantized;
   }

   public static float snapPitchToCameraGCD(float currentPitch, float targetPitch) {
      float gcd = getGCDValue();
      if (gcd <= 0.0F) {
         return targetPitch;
      }
      float delta = targetPitch - currentPitch;
      float quantized = Math.round(delta / gcd) * gcd;
      return currentPitch + quantized;
   }

   public static float getGCDValue() {
      return (float)(getGCD() * 0.15);
   }

   public static float getGCD() {

      double sensitivity = 0.5D;
      if (mc != null && mc.options != null && mc.options.getMouseSensitivity() != null) {
         sensitivity = mc.options.getMouseSensitivity().getValue();
      }
      sensitivity = MathHelper.clamp(sensitivity, 0.0D, 1.0D);
      double f = sensitivity * 0.6000000238418579D + 0.20000000298023224D;
      return (float)(f * f * f * 8.0D);
   }

   public static float getDeltaMouse(float delta) {
      return Math.round(delta / getGCDValue());
   }
}
