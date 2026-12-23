package realclient.module.impl.combat.newreleon.aura.target;

import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import realclient.module.impl.combat.newreleon.NEWAttackAura;
import realclient.module.impl.combat.newreleon.aura.NEWAngleConnection;

/**
 * SantaClient's "Ignore walls RW": walls do not matter for choosing and hitting the aura's target, and every
 * hit is sent twice.
 */
public final class NEWWallBypass {
    private static Entity cachedEntity;
    private static Vec3d cachedEyes;
    private static Box cachedBox;
    private static Vec3d cachedPoint;

    private NEWWallBypass() {
    }

    /** The bypass is on and this is the entity the enabled aura is fighting. */
    public static boolean applies(Entity target) {
        NEWAttackAura aura = NEWAttackAura.getInstance();
        return target != null && aura != null && aura.isEnabled() && aura.wallsIgnored() && aura.getTarget() == target;
    }

    /** Distance to the target is inside the reach and the current rotation points at its hitbox, walls or not. */
    public static boolean canHit(Entity target) {
        MinecraftClient mc = MinecraftClient.getInstance();
        NEWAttackAura aura = NEWAttackAura.getInstance();
        if (mc.player == null || mc.world == null || aura == null) return false;
        double reach = aura.attackDistance();
        Vec3d eyes = mc.player.getEyePos();
        if (eyes.distanceTo(reachPoint(mc, target, reach)) > reach) return false;
        double look = reach + aura.getLookRange().getFloat() + 0.35;
        Box box = target.getBoundingBox();
        Vec3d direction = NEWAngleConnection.INSTANCE.getRotation().toVector();
        return box.contains(eyes) || box.raycast(eyes, eyes.add(direction.multiply(look))).isPresent();
    }

    /** The visible point of the hitbox closest to its centre, or the centre when the whole box is hidden. */
    private static Vec3d reachPoint(MinecraftClient mc, Entity target, double reach) {
        Vec3d eyes = mc.player.getEyePos();
        Box box = target.getBoundingBox();
        if (cachedEntity == target && eyes.equals(cachedEyes) && box.equals(cachedBox)) return cachedPoint;
        Vec3d center = box.getCenter();
        Vec3d best = null;
        double bestDistance = Double.POSITIVE_INFINITY;
        for (double x = box.minX; x <= box.maxX; x += 0.1) {
            for (double y = box.minY; y <= box.maxY; y += 0.1) {
                for (double z = box.minZ; z <= box.maxZ; z += 0.1) {
                    Vec3d point = new Vec3d(x, y, z);
                    double distance = center.squaredDistanceTo(point);
                    if (distance >= bestDistance || eyes.squaredDistanceTo(point) > reach * reach) continue;
                    if (mc.world.raycast(new RaycastContext(eyes, point, RaycastContext.ShapeType.COLLIDER,
                            RaycastContext.FluidHandling.NONE, mc.player)).getType() != HitResult.Type.BLOCK) {
                        bestDistance = distance;
                        best = point;
                    }
                }
            }
        }
        cachedEntity = target;
        cachedEyes = eyes;
        cachedBox = box;
        cachedPoint = best != null ? best : center;
        return cachedPoint;
    }
}
