package realclient.utils.silentrot.elytra;

import realclient.utils.silentrot.access.EntityRotationAccessor;
import realclient.mixin.LivingEntityPhysicsAccessor;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

public final class ElytraPrediction {

    public static boolean exceedsPredictThreshold(double var0, double var2) {
        return var0 * 20.0 > var2;
    }

    public static Vec3d closest(Vec3d vector, Box bounds) {
        double var2 = vector.x;
        var2 = MathHelper.clamp(var2, bounds.minX, bounds.maxX);
        double var4 = vector.y;
        var4 = MathHelper.clamp(var4, bounds.minY, bounds.maxY);
        double var6 = vector.z;
        return new Vec3d(var2, var4, MathHelper.clamp(var6, bounds.minZ, bounds.maxZ));
    }

    public static Vec3d flightRaw(ClientPlayerEntity player, Vec3d vector, double var2, double var4) {
        Vec3d lookAngle = player.getRotationVector();
        float var7 = player.getPitch() * (float) (Math.PI / 180.0);
        double var8 = Math.sqrt(lookAngle.x * lookAngle.x + lookAngle.z * lookAngle.z);
        double var10 = vector.horizontalLength();
        double var12 = player.getVelocity().y <= 0.0 && 
            player.hasStatusEffect(StatusEffects.SLOW_FALLING) ? Math.min(player.getFinalGravity(), 0.01) : player.getFinalGravity();
        double var14 = MathHelper.square(Math.cos(var7));
        Vec3d vector2 = vector.add(0.0, var12 * (-1.0 + var14 * 0.75), 0.0);
        if (vector2.y < 0.0 && var8 > 0.0) {
            double var16 = vector2.y * -0.1 * var14;
            vector2 = vector2.add(lookAngle.x * var16 / var8, var16, lookAngle.z * var16 / var8);
        }
        if (var7 < 0.0F && var8 > 0.0) {
            double var19 = var10 * -MathHelper.sin(var7) * var4;
            vector2 = vector2.add(-lookAngle.x * var19 / var8, var19 * var2, -lookAngle.z * var19 / var8);
        }
        if (var8 > 0.0) {
            vector2 = vector2.add((lookAngle.x / var8 * var10 - vector2.x) * 0.1, 0.0, (lookAngle.z / var8 * var10 - vector2.z) * 0.1);
        }
        return vector2;
    }

    private ElytraPrediction() {
    }

    public static float yaw(LivingEntity entity) {
        return ((EntityRotationAccessor) entity).silentrot$resolvedYaw();
    }

    public static Vec3d simulate(Vec3d vector, Vec3d vector2, float var2, double var3, boolean var5) {
        float var6 = var2 * (float) (Math.PI / 180.0);
        double var7 = Math.sqrt(vector2.x * vector2.x + vector2.z * vector2.z);
        boolean var9 = var7 > 0.0;
        double var10 = var9 ? vector2.x / var7 : 0.0;
        double var12 = var9 ? vector2.z / var7 : 0.0;
        double var14 = MathHelper.square(Math.cos(var6));
        double var16 = -1.0 + var14 * 0.75;
        double var18 = var3 * var16;
        double var20 = Math.min(var3, 0.01) * var16;
        double var22 = -0.1 * var14;
        boolean var24 = var6 < 0.0F && var9;
        double var25 = -MathHelper.sin(var6) * 0.04;
        double var27 = vector.x;
        double var29 = vector.y;
        double var31 = vector.z;
        double var33 = 0.0;
        double var35 = 0.0;
        double var37 = 0.0;
        for (int index = 0; index < 8; index++) {
            double var40 = Math.sqrt(var27 * var27 + var31 * var31);
            double var44 = var29 + (var5 && var29 <= 0.0 ? var20 : var18);
            if (var9 && var44 < 0.0) {
                double var42 = var44 * var22;
                var27 += var10 * var42;
                var44 += var42;
                var31 += var12 * var42;
            }
            if (var24) {
                double var45 = var40 * var25;
                var27 -= var10 * var45;
                var44 += var45 * 3.2;
                var31 -= var12 * var45;
            }
            if (var9) {
                var27 += (var10 * var40 - var27) * 0.1;
                var31 += (var12 * var40 - var31) * 0.1;
            }
            var33 += var27 *= 0.99F;
            var35 += var29 = var44 * 0.98F;
            var37 += var31 *= 0.99F;
        }
        return new Vec3d(var33, var35, var37);
    }

    public static Vec3d flightStep(ClientPlayerEntity player, Vec3d vector, double var2) {
        Vec3d vector2 = flightRaw(player, vector, var2, 0.04);
        return vector2.multiply(0.99F, 0.98F, 0.99F);
    }

    public static Vec3d predictOffset(LivingEntity entity, float var1) {
        if (entity != null && Float.isFinite(var1) && var1 != 0.0F) {
            float var2 = pitch(entity);
            Vec3d vector = Vec3d.fromPolar(var2, yaw(entity));
            Vec3d vector2 = simulate(
                entity.getVelocity(), 
                vector, 
                var2, 
                ((LivingEntityPhysicsAccessor) entity).silentrot$getEffectiveGravity(), 
                entity.hasStatusEffect(StatusEffects.SLOW_FALLING));
            double var5 = vector2.lengthSquared();
            if (Double.isFinite(var5) && !(var5 < 1.0E-4)) {
                double var7 = Math.sqrt(var5);
                float var9 = (float) (var7 / 8.0);
                return vector2.multiply(1.0 / var7).multiply(var1 * var9);
            } else {
                return Vec3d.ZERO;
            }
        } else {
            return Vec3d.ZERO;
        }
    }

    public static float pitch(LivingEntity entity) {
        return ((EntityRotationAccessor) entity).silentrot$resolvedPitch();
    }
}
