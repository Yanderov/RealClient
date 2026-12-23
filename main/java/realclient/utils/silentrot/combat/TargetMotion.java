package realclient.utils.silentrot.combat;

import realclient.utils.silentrot.elytra.ElytraInterceptPlanner;
import net.minecraft.util.math.Vec3d;

public final class TargetMotion {

    private float lastPitch;

    private boolean wasGliding;

    private Vec3d position;

    private boolean networkSampling;

    private int lastTick;

    private float lastYaw;

    private Motion motion = Motion.STILL;

    private static double wrap(double var0) {
        var0 %= 360.0;
        return var0 >= 180.0 ? var0 - 360.0 : (var0 < -180.0 ? var0 + 360.0 : var0);
    }

    private static boolean finite(Vec3d vector) {
        return vector != null && Double.isFinite(vector.x) && Double.isFinite(vector.y) && Double.isFinite(vector.z);
    }

    public Motion sample(
        int lastTick, 
        Vec3d vector, 
        Vec3d vector2, 
        boolean var4, 
        boolean wasGliding, 
        float lastYaw, 
        float lastPitch, 
        double var8, 
        double var10) {
        if (this.networkSampling) {
            this.reset();
        }
        return this.update(lastTick, vector, vector2, var4, wasGliding, lastYaw, lastPitch, var8, var10);
    }

    public void reset() {
        this.position = null;
        this.motion = Motion.STILL;
        this.networkSampling = false;
    }

    public Motion sampleNetwork(
        int lastTick, 
        Vec3d vector, 
        Vec3d vector2, 
        boolean var4, 
        float lastYaw, 
        float lastPitch, 
        double var7, 
        double var9) {
        if (!this.networkSampling) {
            this.reset();
            this.networkSampling = true;
        }
        double var11 = Math.clamp(var9, 0.5, 4.0);
        int var13 = lastTick - this.lastTick;
        return finite(vector) && 
            this.position != null && 
            vector.squaredDistanceTo(this.position) < 1.0E-12 && 
            var13 >= 0 && 
            var13 <= Math.ceil(3.0 * var11) ? this.motion : this.update(
            lastTick, 
            vector, 
            vector2, 
            var4, 
            false, 
            lastYaw, 
            lastPitch, 
            var7, 
            var9);
    }

    private Motion update(
        int lastTick, 
        Vec3d position, 
        Vec3d vector, 
        boolean var4, 
        boolean wasGliding, 
        float lastYaw, 
        float lastPitch, 
        double var8, 
        double var10) {
        if (!finite(position)) {
            this.reset();
            return this.motion;
        } else {
            int var12 = lastTick - this.lastTick;
            if (this.position != null && var12 >= 0 && !(var12 > Math.ceil(5.0 * Math.clamp(var10, 0.5, 4.0)))) {
                if (var12 == 0) {
                    return this.motion;
                }
                Vec3d vector2 = position.subtract(this.position);
                double var14 = var12 / Math.clamp(var10, 0.5, 4.0);
                if (vector2.length() > Math.max(8.0, this.motion.velocity.length() * var14 * 2.0 + 4.0)) {
                    this.motion = Motion.STILL;
                } else {
                    Vec3d vector3 = vector2.multiply(1.0 / var14);
                    Vec3d vector4 = this.motion.velocity;
                    double var18 = vector4.x * vector3.x + vector4.z * vector3.z;
                    boolean var20 = var18 < vector4.horizontalLength() * vector3.horizontalLength() * 0.5;
                    double var21 = wasGliding && 
                        !var20 && 
                        vector3.horizontalLength() >= 0.01 && 
                        vector4.lengthSquared() >= 1.0E-6 ? 0.8 : 1.0;
                    Vec3d vector5 = vector4.lerp(vector3, var21);
                    Vec3d vector6 = new Vec3d(vector5.x, var4 ? 0.0 : vector3.y, vector5.z);
                    double var24 = !var20 && 
                        vector4.horizontalLength() > 0.05 && 
                        vector6.horizontalLength() > 0.05 ? Math.atan2(vector4.x * vector6.z - vector4.z * vector6.x, vector4.x * vector6.x + vector4.z * vector6.z) / var14 : 0.0;
                    Vec3d vector7 = Vec3d.ZERO;
                    if (wasGliding && this.wasGliding) {
                        vector7 = vector3.subtract(vector4)
                            .multiply(1.0 / var14)
                            .subtract(ElytraInterceptPlanner.glide(vector4, this.lastYaw, this.lastPitch, var8)
                            .subtract(vector4));
                        if (vector7.lengthSquared() > 0.36) {
                            vector7 = vector7.normalize().multiply(0.6);
                        }
                    }
                    this.motion = new Motion(
                        vector6, 
                        var24 * 0.5, 
                        !var20 && 
                        !(vector4.horizontalLength() < 0.01) ? (vector6.horizontalLength() - vector4.horizontalLength()) / var14 * 0.4 : 0.0, 
                        wrap(lastYaw - this.lastYaw) / var14, 
                        (lastPitch - this.lastPitch) / var14, 
                        vector7);
                }
            } else {
                Vec3d vector8 = finite(vector) && vector.lengthSquared() <= 144.0 ? vector : Vec3d.ZERO;
                if (var4) {
                    vector8 = new Vec3d(vector8.x, 0.0, vector8.z);
                }
                this.motion = new Motion(vector8, 0.0, 0.0, 0.0, 0.0, Vec3d.ZERO);
            }
            this.position = position;
            this.lastTick = lastTick;
            this.lastYaw = lastYaw;
            this.lastPitch = lastPitch;
            this.wasGliding = wasGliding;
            return this.motion;
        }
    }

    public record Motion(Vec3d velocity, double turn, double acceleration, double yawRate, double pitchRate, Vec3d glideCorrection) {

        public static final Motion STILL = new Motion(Vec3d.ZERO, 0.0, 0.0, 0.0, 0.0, Vec3d.ZERO);

        public Vec3d glideNext(Vec3d vector, float var2, float var3, double var4, int var6) {
            double var7 = 4.0 * (1.0 - Math.exp(-Math.max(0, var6 - 1) / 4.0));
            float var9 = var2 + (float) (Math.clamp(this.yawRate, -15.0, 15.0) * var7);
            float var10 = (float) Math.clamp(var3 + Math.clamp(this.pitchRate, -10.0, 10.0) * var7, -90.0, 90.0);
            return ElytraInterceptPlanner.glide(vector, var9, var10, var4).add(this.glideCorrection.multiply(Math.exp(-(var6 - 1) / 3.0)));
        }

        public Vec3d horizontalAt(int var1) {
            double var2 = 3.0 * (1.0 - Math.exp(-var1 / 3.0));
            double var4 = Math.atan2(this.velocity.z, this.velocity.x) + Math.clamp(this.turn, -0.18, 0.18) * var2;
            double var6 = Math.clamp(this.velocity.horizontalLength() + Math.clamp(this.acceleration, -0.08, 0.08) * var2, 0.0, this.velocity.horizontalLength() * 1.3 + 0.02);
            return new Vec3d(Math.cos(var4) * var6, 0.0, Math.sin(var4) * var6);
        }
    }
}
