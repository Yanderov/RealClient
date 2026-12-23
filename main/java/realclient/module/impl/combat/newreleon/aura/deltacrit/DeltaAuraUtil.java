package realclient.module.impl.combat.newreleon.aura.deltacrit;

import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.fluid.FluidState;
import net.minecraft.registry.tag.FluidTags;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/** Condition-for-condition port of Delta AuraUtil's non-rotation combat helpers. */
public final class DeltaAuraUtil {
    private static final MinecraftClient MC = MinecraftClient.getInstance();
    private static final double[] SURFACE_STEPS = {
            0.0D, 0.125D, 0.25D, 0.375D, 0.5D, 0.625D, 0.75D, 0.875D, 1.0D
    };

    private DeltaAuraUtil() {
    }

    public static double squaredDistanceToBox(Vec3d eye, Entity entity) {
        Box box = entity.getBoundingBox();
        double cx = MathHelper.clamp(eye.x, box.minX, box.maxX);
        double cy = MathHelper.clamp(eye.y, box.minY, box.maxY);
        double cz = MathHelper.clamp(eye.z, box.minZ, box.maxZ);
        double dx = cx - eye.x;
        double dy = cy - eye.y;
        double dz = cz - eye.z;
        return dx * dx + dy * dy + dz * dz;
    }

    public static double squaredDistanceToBox(Entity entity) {
        return MC.player == null ? Double.POSITIVE_INFINITY : squaredDistanceToBox(MC.player.getEyePos(), entity);
    }

    public static boolean inRange(Entity entity, double reach) {
        return entity != null && squaredDistanceToBox(entity) <= reach * reach;
    }

    public static boolean raycastClosestPoint(LivingEntity entity, double distance) {
        if (MC.player == null) {
            return false;
        }
        Vec3d eye = MC.player.getEyePos();
        Box box = entity.getBoundingBox();
        double cx = MathHelper.clamp(eye.x, box.minX, box.maxX);
        double cy = MathHelper.clamp(eye.y, box.minY, box.maxY);
        double cz = MathHelper.clamp(eye.z, box.minZ, box.maxZ);
        Vec3d delta = new Vec3d(cx - eye.x, cy - eye.y, cz - eye.z);
        float yaw = (float) MathHelper.wrapDegrees(Math.toDegrees(Math.atan2(delta.z, delta.x)) - 90.0D);
        float pitch = (float) -Math.toDegrees(Math.atan2(delta.y, Math.hypot(delta.x, delta.z)));
        return raycast(eye, yaw, pitch, distance, entity, true);
    }

    public static boolean raycast(float yaw, float pitch, double distance, Entity entity, boolean throughWalls) {
        if (MC.player == null) {
            return false;
        }
        return raycast(MC.player.getEyePos(), yaw, pitch, distance, entity, throughWalls);
    }

    public static boolean raycast(Vec3d origin, float yaw, float pitch, double distance,
                                  Entity entity, boolean throughWalls) {
        if (MC.player == null || MC.world == null || entity == null) {
            return false;
        }
        Vec3d direction = Vec3d.fromPolar(pitch, yaw).multiply(distance);
        Optional<Vec3d> hit = entity.getBoundingBox().contains(origin)
                ? Optional.of(origin)
                : entity.getBoundingBox().raycast(origin, origin.add(direction));
        if (hit.isEmpty()) {
            return false;
        }
        return throughWalls || MC.world.raycast(new RaycastContext(
                origin, hit.get(), RaycastContext.ShapeType.OUTLINE,
                RaycastContext.FluidHandling.NONE, MC.player)).getType() == HitResult.Type.MISS;
    }

    public static boolean hasVisibleSurfacePoint(Vec3d from, LivingEntity entity, double reach) {
        if (MC.player == null || MC.world == null || entity == null) {
            return false;
        }
        Box box = entity.getBoundingBox();
        int last = SURFACE_STEPS.length - 1;
        double reachSquared = reach * reach;
        for (int ix = 0; ix <= last; ix++) {
            for (int iy = 0; iy <= last; iy++) {
                for (int iz = 0; iz <= last; iz++) {
                    if (ix > 0 && ix < last && iy > 0 && iy < last && iz > 0 && iz < last) {
                        continue;
                    }
                    Vec3d point = new Vec3d(
                            MathHelper.lerp(SURFACE_STEPS[ix], box.minX, box.maxX),
                            MathHelper.lerp(SURFACE_STEPS[iy], box.minY, box.maxY),
                            MathHelper.lerp(SURFACE_STEPS[iz], box.minZ, box.maxZ));
                    double distanceSquared = from.squaredDistanceTo(point);
                    if (distanceSquared > reachSquared) {
                        continue;
                    }
                    Vec3d end = point.add(from.subtract(point)
                            .multiply(0.05000000993895991D / Math.sqrt(distanceSquared)));
                    if (MC.world.raycast(new RaycastContext(from, end,
                            RaycastContext.ShapeType.OUTLINE,
                            RaycastContext.FluidHandling.NONE,
                            MC.player)).getType() == HitResult.Type.MISS) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    public static boolean canPrepare(int ticks, LivingEntity target, boolean checks) {
        return MC.player != null && DeltaCritTimingPolicy.preparationReady(
                checks,
                ticks,
                raycastClosestPoint(target, 3.0D),
                MC.player.getAttackCooldownProgress(0.5F),
                hasOpenPredictedFeetSpace());
    }

    public static boolean hasOpenPredictedFeetSpace() {
        if (MC.player == null || MC.world == null) {
            return false;
        }
        double dy = (MC.player.getVelocity().y - 0.08000000049877275D) * 0.9799995837206814D;
        if (dy >= 0.0D) {
            return false;
        }
        Box moved = MC.player.getBoundingBox().offset(0.0D, dy, 0.0D);
        Box feet = new Box(moved.minX, moved.minY - 0.010000001417203743D, moved.minZ,
                moved.maxX, moved.minY, moved.maxZ);
        return MC.world.isBlockSpaceEmpty(MC.player, feet);
    }

    public static Vec3d findAimVector(Vec3d eye, LivingEntity target, double reach,
                                     boolean throughWalls, boolean holdingMace) {
        Box box = target.getBoundingBox();
        Vec3d aimEye = !holdingMace || MC.player == null ? eye : eye.add(MC.player.getVelocity());
        double middleX = (box.minX + box.maxX) * 0.5D;
        double middleZ = (box.minZ + box.maxZ) * 0.5D;
        Vec3d targetEye = target.getEntityPos().add(0.0D, target.getStandingEyeHeight(), 0.0D);
        double distanceToTargetEye = aimEye.distanceTo(targetEye);
        Vec3d aimOrigin = holdingMace && distanceToTargetEye > 3.0D
                ? new Vec3d(aimEye.x, targetEye.y, aimEye.z)
                : aimEye;
        double blendDistance = holdingMace ? Math.min(distanceToTargetEye, 3.0D) : distanceToTargetEye;
        double aimHeight = holdingMace && distanceToTargetEye > 3.0D ? targetEye.y : aimEye.y;
        double y = MathHelper.lerp(MathHelper.clamp(blendDistance / 3.0D, 0.0D, 1.0D),
                box.minY, MathHelper.clamp(aimHeight, box.minY, box.maxY));

        List<Vec3d> points = new ArrayList<>();
        points.add(new Vec3d(middleX, y, middleZ));
        int last = SURFACE_STEPS.length - 1;
        for (int ix = 0; ix <= last; ix++) {
            for (int iy = 0; iy <= last; iy++) {
                for (int iz = 0; iz <= last; iz++) {
                    if (ix == 0 || ix == last || iy == 0 || iy == last || iz == 0 || iz == last) {
                        points.add(new Vec3d(
                                MathHelper.lerp(SURFACE_STEPS[ix], box.minX, box.maxX),
                                MathHelper.lerp(SURFACE_STEPS[iy], box.minY, box.maxY),
                                MathHelper.lerp(SURFACE_STEPS[iz], box.minZ, box.maxZ)));
                    }
                }
            }
        }

        for (double padding : new double[]{0.0D, 0.20000001551382535D}) {
            List<Vec3d> visible = collectReachable(points, aimOrigin, target, reach, padding, holdingMace, false);
            if (!visible.isEmpty()) {
                return closestToCentroid(visible).subtract(aimOrigin);
            }
            if (throughWalls) {
                List<Vec3d> through = collectReachable(points, aimOrigin, target, reach, padding, holdingMace, true);
                if (!through.isEmpty()) {
                    return closestToCentroid(through).subtract(aimOrigin);
                }
            }
        }
        return Vec3d.ZERO;
    }

    private static List<Vec3d> collectReachable(List<Vec3d> points, Vec3d origin, LivingEntity target,
                                                 double reach, double padding, boolean holdingMace,
                                                 boolean throughWalls) {
        List<Vec3d> result = new ArrayList<>();
        for (Vec3d point : points) {
            Vec3d delta = point.subtract(origin);
            double length = delta.length();
            double limit = reach + padding;
            if (!holdingMace && length > limit) {
                continue;
            }
            float traceDistance = (float) (holdingMace
                    ? length + padding + 0.010000001417203743D
                    : limit);
            float yaw = (float) MathHelper.wrapDegrees(Math.toDegrees(Math.atan2(delta.z, delta.x)) - 90.0D);
            float pitch = (float) -Math.toDegrees(Math.atan2(delta.y, Math.hypot(delta.x, delta.z)));
            if (raycast(origin, yaw, pitch, traceDistance, target, throughWalls)) {
                result.add(point);
            }
        }
        return result;
    }

    private static Vec3d closestToCentroid(List<Vec3d> points) {
        Vec3d centroid = points.stream().reduce(Vec3d.ZERO, Vec3d::add)
                .multiply(1.0D / points.size());
        return points.stream().min(Comparator.comparingDouble(point -> point.squaredDistanceTo(centroid)))
                .orElse(Vec3d.ZERO);
    }

    public static boolean canCriticalHit() {
        if (MC.player == null || MC.player.getEntityWorld() == null) {
            return false;
        }
        BlockPos eye = BlockPos.ofFloored(MC.player.getEyePos());
        FluidState fluid = MC.player.getEntityWorld().getFluidState(eye);
        return DeltaCriticalEnvironmentPolicy.canCriticalHit(
                MC.player.hasStatusEffect(StatusEffects.LEVITATION),
                MC.player.hasStatusEffect(StatusEffects.BLINDNESS),
                fluid.isIn(FluidTags.WATER),
                fluid.isIn(FluidTags.LAVA),
                MC.player.getAbilities().flying,
                MC.player.isGliding(),
                MC.player.isClimbing(),
                MC.player.hasVehicle());
    }

    public static boolean isCriticalState() {
        return MC.player != null && DeltaCriticalEnvironmentPolicy.isCriticalState(
                canCriticalHit(), MC.player.fallDistance, MC.player.isOnGround());
    }
}
