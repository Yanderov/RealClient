package realclient.utils.silentrot.combat;

import java.util.function.DoubleFunction;
import net.minecraft.util.math.Vec3d;

public final class ProjectileSolver {

    public static final double DRAG = 0.99;

    public static final double GRAVITY = 0.05;

    public static final int MAX_FLIGHT_TICKS = 80;

    private static Vec3d requiredVelocity(Vec3d vector, Vec3d vector2, Vec3d vector3, double var3) {
        double var5 = dragSum(var3);
        double var7 = 4.999999999999996 * (var3 - var5);
        return vector3.subtract(vector).add(0.0, var7, 0.0).multiply(1.0 / var5).subtract(vector2);
    }

    public static float trackPitch(float var0, float var1, float var2) {
        return !Float.isFinite(var2) ? smoothPitch(var0, var1) : Math.clamp(var0 + Math.clamp(var1 - var2 + (var2 - var0) * 0.65F, -12.0F, 12.0F), -90.0F, 90.0F);
    }

    public static float smoothPitch(float var0, float var1) {
        return Math.clamp(var0 + Math.clamp((var1 - var0) * 0.65F, -12.0F, 12.0F), -90.0F, 90.0F);
    }

    public static double networkDelayTicks(int var0, double var1) {
        return Double.isFinite(var1) && !(var1 <= 0.0) && var0 > 0 ? Math.min(4.0, var0 * var1 / 1000.0) : 0.0;
    }

    private ProjectileSolver() {
    }

    private static double angleDelta(double var0, double var2) {
        double var4 = (var0 - var2) % 360.0;
        if (var4 >= 180.0) {
            var4 -= 360.0;
        }
        if (var4 < -180.0) {
            var4 += 360.0;
        }
        return var4;
    }

    public static Solution solve(Vec3d vector, Vec3d vector2, double var2, DoubleFunction<Vec3d> doubleFunction) {
        if (Double.isFinite(var2) && !(var2 <= 0.0)) {
            double var5 = 0.001;
            for (double var7 = 0.25; var7 <= 80.0; var7 += 0.25) {
                Vec3d vector3 = requiredVelocity(vector, vector2, (Vec3d) doubleFunction.apply(var7), var7);
                double var10 = vector3.lengthSquared() - var2 * var2;
                if (!Double.isFinite(var10)) {
                    return null;
                }
                if (var10 <= 0.0) {
                    double var12 = var5;
                    double var14 = var7;
                    for (int index = 0; index < 18; index++) {
                        double var17 = (var12 + var14) * 0.5;
                        Vec3d vector4 = requiredVelocity(vector, vector2, (Vec3d) doubleFunction.apply(var17), var17);
                        if (vector4.lengthSquared() > var2 * var2) {
                            var12 = var17;
                        } else {
                            var14 = var17;
                        }
                    }
                    double flightTicks = (var12 + var14) * 0.5;
                    Vec3d vector5 = requiredVelocity(vector, vector2, (Vec3d) doubleFunction.apply(flightTicks), flightTicks);
                    float yaw = (float) Math.toDegrees(Math.atan2(-vector5.x, vector5.z));
                    float pitch = (float) (-Math.toDegrees(Math.atan2(vector5.y, Math.hypot(vector5.x, vector5.z))));
                    if (Float.isFinite(yaw) && Float.isFinite(pitch)) {
                        return new Solution(yaw, pitch, flightTicks, vector5.add(vector2));
                    }
                    return null;
                }
                var5 = var7;
            }
            return null;
        } else {
            return null;
        }
    }

    private static double dragSum(double var0) {
        double var2 = Math.floor(var0);
        double var4 = var0 - var2;
        double var6 = Math.exp(var2 * Math.log(0.99));
        return -Math.expm1(var2 * Math.log(0.99)) / 0.010000000000000009 + var4 * var6;
    }

    public static float trackYaw(float var0, float var1, float var2) {
        if (!Float.isFinite(var2)) {
            return smoothYaw(var0, var1);
        } else {
            double var3 = angleDelta(var1, var2);
            double var5 = angleDelta(var2, var0);
            return var0 + (float) Math.clamp(var3 + var5 * 0.65, -30.0, 30.0);
        }
    }

    public static Vec3d positionAt(Vec3d vector, Vec3d vector2, double var2) {
        double var4 = dragSum(var2);
        double var6 = 4.999999999999996 * (var2 - var4);
        return vector.add(vector2.multiply(var4)).add(0.0, -var6, 0.0);
    }

    public static float smoothYaw(float var0, float var1) {
        double var2 = ((double) var1 - var0) % 360.0;
        if (var2 >= 180.0) {
            var2 -= 360.0;
        }
        if (var2 < -180.0) {
            var2 += 360.0;
        }
        return var0 + (float) Math.clamp(var2 * 0.65, -30.0, 30.0);
    }

    public record Solution(float yaw, float pitch, double flightTicks, Vec3d launchVelocity) {
    }
}
