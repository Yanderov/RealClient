package realclient.utils.silentrot.elytra;

import java.util.function.Predicate;
import net.minecraft.util.math.MathHelper;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.Vec3d;

public final class ElytraInterceptPlanner {

    public static final int HORIZON = 36;

    public static final float YAW_STEP = 45.0F;

    private static final double CONTACT_RADIUS = 2.2;

    public static final float PITCH_STEP = 22.0F;

    private static final double[] LEAD_TICKS = new double[] { 0.0, 2.0, 4.0, 7.0, 10.0, 14.0, 20.0, 28.0, 36.0 };

    private static final double[] MOMENTUM_CORRECTION = new double[] { 0.0, 2.5, 5.0 };

    private ElytraInterceptPlanner() {
    }

    public static Vec3d[] forecast(Vec3d vector, Motion motion, int var2) {
        Vec3d[] vectors = new Vec3d[var2 + 1];
        vectors[0] = vector;
        double var4 = Math.min(6.0, motion.velocity.horizontalLength());
        double var6 = Math.atan2(motion.velocity.z, motion.velocity.x);
        double var8 = motion.velocity.y;
        for (int index = 1; index <= var2; index++) {
            double var11 = Math.exp(-(index - 1) / 5.0);
            var6 += MathHelper.clamp(motion.turnRate, -0.22, 0.22) * var11;
            var4 = MathHelper.clamp(var4 + MathHelper.clamp(motion.acceleration, -0.12, 0.12) * var11, 0.0, 6.0);
            var8 = MathHelper.clamp(var8 + MathHelper.clamp(motion.verticalAcceleration, -0.1, 0.1) * var11, -4.0, 4.0);
            vectors[index] = vectors[index - 1].add(Math.cos(var6) * var4, var8, Math.sin(var6) * var4);
        }
        return vectors;
    }

    public static Vec3d glide(Vec3d vector, float var1, float var2, double var3) {
        Vec3d vector2 = Vec3d.fromPolar(var2, var1);
        double var6 = vector2.horizontalLength();
        double var8 = vector.horizontalLength();
        float var10 = var2 * (float) (Math.PI / 180.0);
        double var11 = Math.cos(var10) * Math.cos(var10);
        Vec3d vector3 = vector.add(0.0, var3 * (-1.0 + var11 * 0.75), 0.0);
        if (vector3.y < 0.0 && var6 > 1.0E-8) {
            double var14 = vector3.y * -0.1 * var11;
            vector3 = vector3.add(vector2.x * var14 / var6, var14, vector2.z * var14 / var6);
        }
        if (var2 < 0.0F && var6 > 1.0E-8) {
            double var16 = var8 * -MathHelper.sin(var10) * 0.04;
            vector3 = vector3.add(-vector2.x * var16 / var6, var16 * 3.2, -vector2.z * var16 / var6);
        }
        if (var6 > 1.0E-8) {
            vector3 = vector3.add((vector2.x / var6 * var8 - vector3.x) * 0.1, 0.0, (vector2.z / var6 * var8 - vector3.z) * 0.1);
        }
        return vector3.multiply(0.99F, 0.98F, 0.99F);
    }

    public static Vec3d rocket(Vec3d vector, Vec3d vector2, Boost boost) {
        return vector.add(vector2.x * 0.1 + (vector2.x * boost.horizontal - vector.x) * 0.5, vector2.y * 0.1 + (vector2.y * boost.vertical - vector.y) * 0.5, vector2.z * 0.1 + (vector2.z * boost.horizontal - vector.z) * 0.5);
    }

    public static Plan plan(Flight flight, Vec3d vector, Motion motion, BoostModel boostModel, Predicate<Vec3d> predicate) {
        if (finite(flight.position) && 
            finite(flight.velocity) && 
            finite(vector) && 
            finite(motion.velocity) && 
            Float.isFinite(flight.yaw) && 
            Float.isFinite(flight.pitch) && 
            Double.isFinite(flight.gravity) && 
            Double.isFinite(motion.turnRate) && 
            Double.isFinite(motion.acceleration) && 
            Double.isFinite(motion.verticalAcceleration)) {
            double missDistance = flight.position.distanceTo(vector);
            if (missDistance <= 3.2) {
                return new Plan(predicate.test(vector) ? vector : null, 0.0, 0, missDistance, 1);
            } else {
                Vec3d[] vectors = forecast(vector, motion, 36);
                double var8 = interceptTicks(vector.subtract(flight.position), motion.velocity, Math.max(0.3, flight.velocity.length()));
                Vec3d vector2 = vector.subtract(flight.position).normalize();
                Vec3d vector3 = flight.velocity.subtract(vector2.multiply(flight.velocity.dotProduct(vector2)));
                double var12 = MathHelper.clamp((missDistance - 3.2) / 5.0, 0.0, 1.0);
                Plan plan = predicate.test(vector) ? evaluate(
                    flight, 
                    vector, 
                    vectors, 
                    boostModel, 
                    1) : new Plan(
                    null, 
                    Double.POSITIVE_INFINITY, 
                    0, 
                    missDistance, 
                    0);
                int candidates = 1;
                for (int index = 0; index <= LEAD_TICKS.length; index++) {
                    double var17 = (index == LEAD_TICKS.length ? var8 : LEAD_TICKS[index]) * var12;
                    Vec3d vector4 = vectors[(int) Math.round(MathHelper.clamp(var17, 0.0, 36.0))];
                    for (double var23 : MOMENTUM_CORRECTION) {
                        Vec3d vector5 = vector4.subtract(vector3.multiply(var23 * var12));
                        Vec3d vector6 = vector5.subtract(vector);
                        if (vector6.lengthSquared() > 2304.0) {
                            vector5 = vector.add(vector6.normalize().multiply(48.0));
                        }
                        if (!(vector5.squaredDistanceTo(flight.position) < 0.01) && predicate.test(vector5)) {
                            Plan plan2 = evaluate(flight, vector5, vectors, boostModel, ++candidates);
                            if (plan2.score < plan.score - 1.0E-6) {
                                plan = plan2;
                            }
                        }
                    }
                }
                return new Plan(plan.point, plan.score, plan.closestTick, plan.missDistance, candidates);
            }
        } else {
            return new Plan(finite(vector) ? vector : null, Double.POSITIVE_INFINITY, 0, 0.0, 0);
        }
    }

    public static double interceptTicks(Vec3d vector, Vec3d vector2, double var2) {
        double var4 = vector2.lengthSquared() - var2 * var2;
        double var6 = 2.0 * vector.dotProduct(vector2);
        double var8 = vector.lengthSquared();
        double var10 = Double.POSITIVE_INFINITY;
        if (Math.abs(var4) < 1.0E-8) {
            if (var6 < -1.0E-8) {
                var10 = -var8 / var6;
            }
        } else {
            double var12 = var6 * var6 - 4.0 * var4 * var8;
            if (var12 >= 0.0) {
                double var14 = Math.sqrt(var12);
                double var16 = (-var6 - var14) / (2.0 * var4);
                double var18 = (-var6 + var14) / (2.0 * var4);
                if (var16 >= 0.0) {
                    var10 = var16;
                }
                if (var18 >= 0.0) {
                    var10 = Math.min(var10, var18);
                }
            }
        }
        if (!Double.isFinite(var10)) {
            var10 = vector.length() / Math.max(0.3, var2);
        }
        return MathHelper.clamp(var10, 0.0, 36.0);
    }

    public static boolean finite(Vec3d vector) {
        return vector != null && Double.isFinite(vector.x) && Double.isFinite(vector.y) && Double.isFinite(vector.z);
    }

    private static Plan evaluate(Flight flight, Vec3d vector, Vec3d[] vectors, BoostModel boostModel, int candidates) {
        Vec3d vector2 = flight.position;
        Vec3d vector3 = flight.velocity;
        float var7 = flight.yaw;
        float var8 = flight.pitch;
        double score = Double.POSITIVE_INFINITY;
        double missDistance = Double.POSITIVE_INFINITY;
        int closestTick = 0;
        for (int index = 1; index <= 36; index++) {
            Vec3d vector4 = vector.subtract(vector2);
            if (vector4.lengthSquared() > 0.01) {
                float var16 = (float) Math.toDegrees(Math.atan2(-vector4.x, vector4.z));
                float var17 = (float) (-Math.toDegrees(Math.atan2(vector4.y, Math.hypot(vector4.x, vector4.z))));
                var7 += MathHelper.clamp(MathHelper.wrapDegrees(var16 - var7), -45.0F, 45.0F);
                var8 += MathHelper.clamp(var17 - var8, -22.0F, 22.0F);
            }
            vector3 = glide(vector3, var7, var8, flight.gravity);
            Boost boost = boostModel.at(var7, var8, index);
            if (boost != null) {
                vector3 = rocket(vector3, Vec3d.fromPolar(var8, var7), boost);
            }
            Vec3d vector5 = vector2;
            vector2 = vector2.add(vector3);
            Vec3d vector6 = vector5.subtract(vectors[index - 1]);
            Vec3d vector7 = vector2.subtract(vectors[index]);
            Vec3d vector8 = vector7.subtract(vector6);
            double var21 = vector8.lengthSquared() < 1.0E-8 ? 0.0 : MathHelper.clamp(-vector6.dotProduct(vector8) / vector8.lengthSquared(), 0.0, 1.0);
            double missDistance2 = vector6.add(vector8.multiply(var21)).length();
            if (missDistance2 <= 2.2) {
                return new Plan(vector, -100 + index - 1 + var21, index, missDistance2, candidates);
            }
            double var25 = missDistance2 + index * 0.035 * Math.max(0.5, flight.velocity.length());
            if (var25 < score) {
                score = var25;
                missDistance = missDistance2;
                closestTick = index;
            }
        }
        return new Plan(vector, score, closestTick, missDistance, candidates);
    }

    public record Boost(double horizontal, double vertical) {
    }

    @FunctionalInterface
    public interface BoostModel {

        Boost at(float var1, float var2, int var3);
    }

    public record Flight(Vec3d position, Vec3d velocity, float yaw, float pitch, double gravity) {
    }

    public record Motion(Vec3d velocity, double turnRate, double acceleration, double verticalAcceleration) {

        public static final Motion STILL = new Motion(Vec3d.ZERO, 0.0, 0.0, 0.0);
    }

    public static final class MotionTracker {

        private int lastTick;

        private Motion motion;

        private Vec3d position;

        private Vec3d velocity = Vec3d.ZERO;

        public Motion sample(int lastTick, Vec3d position, Vec3d vector) {
            if (!ElytraInterceptPlanner.finite(position)) {
                this.reset();
                return Motion.STILL;
            } else {
                int var4 = lastTick - this.lastTick;
                if (this.position == null || var4 < 0 || var4 > 4) {
                    this.position = position;
                    this.lastTick = lastTick;
                    this.velocity = ElytraInterceptPlanner.finite(vector) && vector.lengthSquared() <= 36.0 ? vector : Vec3d.ZERO;
                    return this.motion = new Motion(this.velocity, 0.0, 0.0, 0.0);
                } else if (var4 == 0) {
                    return this.motion;
                } else {
                    Vec3d vector2 = position.subtract(this.position);
                    this.position = position;
                    this.lastTick = lastTick;
                    if (vector2.length() > Math.max(8.0, this.velocity.length() * var4 + 4.0)) {
                        this.velocity = Vec3d.ZERO;
                        return this.motion = Motion.STILL;
                    } else {
                        Vec3d vector3 = vector2.multiply(1.0 / var4);
                        Vec3d vector4 = this.velocity;
                        this.velocity = vector3.lengthSquared() < 0.0025 ? vector3 : vector4.lerp(vector3, 0.65);
                        double var8 = vector4.horizontalLength() > 0.1 && 
                            this.velocity.horizontalLength() > 0.1 ? Math.atan2(vector4.x * this.velocity.z - vector4.z * this.velocity.x, vector4.x * this.velocity.x + vector4.z * this.velocity.z) / var4 : 0.0;
                        this.motion = new Motion(this.velocity, var8 * 0.65, (this.velocity.horizontalLength() - vector4.horizontalLength()) / var4 * 0.5, (this.velocity.y - vector4.y) / var4 * 0.5);
                        return this.motion;
                    }
                }
            }
        }

        public void reset() {
            this.position = null;
            this.velocity = Vec3d.ZERO;
            this.motion = Motion.STILL;
        }

        public MotionTracker() {
            this.motion = Motion.STILL;
        }
    }

    public record Plan(Vec3d point, double score, int closestTick, double missDistance, int candidates) {
    }
}
