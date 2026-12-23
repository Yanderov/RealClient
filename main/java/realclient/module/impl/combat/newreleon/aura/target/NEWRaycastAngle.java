package realclient.module.impl.combat.newreleon.aura.target;

import realclient.module.impl.combat.newreleon.aura.NEWAngle;
import realclient.module.impl.combat.newreleon.aura.NEWAngleConnection;
import realclient.module.impl.combat.newreleon.aura.attack.NEWStrikerConstructor;

import java.util.Objects;
import java.util.function.Predicate;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.projectile.ProjectileUtil;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;

public final class NEWRaycastAngle {
    private NEWRaycastAngle() {
    }

    public static BlockHitResult raycast(double range, NEWAngle angle, boolean includeFluids) {
        MinecraftClient client = MinecraftClient.getInstance();
        return raycast(Objects.requireNonNull(client.player).getCameraPosVec(1.0F), range, angle, includeFluids);
    }

    public static BlockHitResult raycast(Vec3d vec, double range, NEWAngle angle, boolean includeFluids) {
        MinecraftClient client = MinecraftClient.getInstance();
        Entity entity = client.getCameraEntity();
        if (entity == null || client.world == null) {
            return null;
        }
        Vec3d rotationVec = angle.toVector();
        Vec3d end = vec.add(rotationVec.x * range, rotationVec.y * range, rotationVec.z * range);
        RaycastContext.FluidHandling fluidHandling = includeFluids ? RaycastContext.FluidHandling.ANY : RaycastContext.FluidHandling.NONE;
        return client.world.raycast(new RaycastContext(vec, end, RaycastContext.ShapeType.OUTLINE, fluidHandling, entity));
    }

    public static BlockHitResult raycast(Vec3d start, Vec3d end, RaycastContext.ShapeType shapeType) {
        MinecraftClient client = MinecraftClient.getInstance();
        return raycast(start, end, shapeType, RaycastContext.FluidHandling.NONE, client.player);
    }

    public static BlockHitResult raycast(Vec3d start, Vec3d end, RaycastContext.ShapeType shapeType, RaycastContext.FluidHandling fluidHandling, Entity entity) {
        MinecraftClient client = MinecraftClient.getInstance();
        World level = client.world;
        return level == null ? null : level.raycast(new RaycastContext(start, end, shapeType, fluidHandling, entity));
    }

    public static EntityHitResult raytraceEntity(double range, NEWAngle angle, Predicate<Entity> filter) {
        MinecraftClient client = MinecraftClient.getInstance();
        Entity entity = client.player;
        if (entity == null) {
            return null;
        }
        Vec3d cameraVec = entity.getCameraPosVec(1.0F);
        Vec3d rotationVec = angle.toVector();
        Vec3d end = cameraVec.add(rotationVec.x * range, rotationVec.y * range, rotationVec.z * range);
        Box box = entity.getBoundingBox().stretch(rotationVec.multiply(range)).expand(1.0, 1.0, 1.0);
        return ProjectileUtil.raycast(entity, cameraVec, end, box, e -> !e.isSpectator() && filter.test(e), range * range);
    }

    public static boolean rayTrace(NEWStrikerConstructor.NEWAttackPerpetratorConfigurable config) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player != null && config.getTarget() != null && client.player.isGliding() && config.getTarget().isGliding()) {
            return true;
        }
        if (NEWWallBypass.applies(config.getTarget())) {
            return NEWWallBypass.canHit(config.getTarget());
        }
        return rayTrace(NEWAngleConnection.INSTANCE.getRotation().toVector(), config.getMaximumRange() - 0.25F, config.getBox());
    }

    public static boolean rayTrace(double range, Box box) {
        return rayTrace(NEWAngleConnection.INSTANCE.getRotation().toVector(), range - 0.25F, box);
    }

    public static boolean rayTrace(Vec3d clientVec, double range, Box box) {
        MinecraftClient client = MinecraftClient.getInstance();
        Vec3d cameraVec = Objects.requireNonNull(client.player).getEyePos();
        return box != null && (box.contains(cameraVec) || box.raycast(cameraVec, cameraVec.add(clientVec.multiply(range))).isPresent());
    }
}
