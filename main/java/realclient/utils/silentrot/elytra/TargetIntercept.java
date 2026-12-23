package realclient.utils.silentrot.elytra;

import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

public final class TargetIntercept {

    private Vec3d velocity;

    private int sampleTick = Integer.MIN_VALUE;

    private Vec3d turn;

    private boolean sampled;

    public void reset() {
        this.sampled = false;
        this.sampleTick = Integer.MIN_VALUE;
        this.velocity = this.turn = Vec3d.ZERO;
    }

    public static double solveInterceptTicks(Vec3d vector, Vec3d vector2, double var2) {
        double var4 = vector2.lengthSquared() - var2 * var2;
        double var6 = 2.0 * vector.dotProduct(vector2);
        double var8 = vector.lengthSquared();
        if (Math.abs(var4) < 1.0E-7) {
            return Math.abs(var6) < 1.0E-7 ? Double.NaN : -var8 / var6;
        } else {
            double var10 = var6 * var6 - 4.0 * var4 * var8;
            if (var10 < 0.0) {
                return Double.NaN;
            } else {
                double var12 = Math.sqrt(var10);
                double var14 = (-var6 - var12) / (2.0 * var4);
                double var16 = (-var6 + var12) / (2.0 * var4);
                double var18 = Double.POSITIVE_INFINITY;
                if (var14 > 0.0) {
                    var18 = var14;
                }
                if (var16 > 0.0) {
                    var18 = Math.min(var18, var16);
                }
                return Double.isFinite(var18) ? var18 : Double.NaN;
            }
        }
    }

    public Vec3d point(
        Vec3d vector, 
        Vec3d vector2, 
        Vec3d vector3, 
        Vec3d vector4, 
        double var5, 
        double var7, 
        double var9, 
        double var11, 
        int sampleTick) {
        Vec3d velocity = vector3;
        if (vector3.lengthSquared() < 1.0E-6) {
            velocity = vector4.multiply(Math.max(var5 / 20.0, 0.25));
        }
        if (!this.sampled) {
            this.sampled = true;
            this.sampleTick = sampleTick;
            this.velocity = velocity;
            this.turn = Vec3d.ZERO;
        } else if (this.sampleTick != sampleTick) {
            Vec3d vector5 = this.velocity;
            this.velocity = vector5.multiply(0.35).add(velocity.multiply(0.65));
            this.turn = this.turn.multiply(0.45).add(this.velocity.subtract(vector5).multiply(0.55));
            this.sampleTick = sampleTick;
        }
        Vec3d vector6 = vector2.subtract(vector);
        double var16 = vector6.length();
        double var18 = MathHelper.clamp(var7, 1.15, 3.5);
        double var20 = solveInterceptTicks(vector6, this.velocity, var18);
        if (!Double.isFinite(var20) || var20 <= 0.0) {
            var20 = var16 / Math.max(0.4, var18 - this.velocity.length() * 0.65);
        }
        double var29 = MathHelper.clamp(var20 * (0.75 + var9 * 0.2), 1.0, 7.0 + var9 * 2.5);
        Vec3d vector7 = this.velocity.multiply(var29);
        double var23 = var11 + 2.0;
        if (vector7.lengthSquared() > 1.0E-6 && vector7.length() < var23) {
            vector7 = vector7.normalize().multiply(var23);
        }
        Vec3d vector8 = this.turn.multiply(0.32 * var29 * var29);
        double var26 = Math.min(4.5, Math.max(1.0, var16 * 0.22));
        if (vector8.lengthSquared() > var26 * var26) {
            vector8 = vector8.normalize().multiply(var26);
        }
        return vector2.add(vector7).add(vector8);
    }

    public TargetIntercept() {
        this.velocity = Vec3d.ZERO;
        this.turn = Vec3d.ZERO;
    }
}
