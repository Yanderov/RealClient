package vesence.module.impl.combat.newreleon.aura.rotations;

import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import vesence.module.impl.combat.newreleon.aura.NEWAngle;
import vesence.module.impl.combat.newreleon.aura.impl.NEWRotateConstructor;

/**
 * SantaClient's "ReallyWorld" rotation: aims slightly above the middle of the body, at the top of the hitbox when
 * a block is in the way, with a slow random drift and a speed limit per millisecond.
 */
public final class NEWReallyWorldAngle extends NEWRotateConstructor {
    private static float driftYaw;
    private static float driftPitch;
    private static float wantedYaw;
    private static float wantedPitch;
    private static long driftChangedAt;
    private static long lastAt;

    public NEWReallyWorldAngle() {
        super("ReallyWorld");
    }

    /** The drift is smooth across ticks but must not survive a session change. */
    public static void resetState() {
        driftYaw = 0.0F;
        driftPitch = 0.0F;
        wantedYaw = 0.0F;
        wantedPitch = 0.0F;
        driftChangedAt = 0L;
        lastAt = 0L;
    }

    @Override
    public NEWAngle limitAngleChange(NEWAngle current, NEWAngle target, Vec3d point, Entity entity) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null) return target;
        if (current == null) current = new NEWAngle(mc.player.getYaw(), mc.player.getPitch());

        NEWAngle wanted;
        if (entity instanceof LivingEntity living) {
            Box box = living.getBoundingBox();
            Vec3d center = box.getCenter();
            Vec3d aim = new Vec3d(center.x, MathHelper.clamp(center.y + 0.3, box.minY + 0.1, box.maxY - 0.1), center.z);
            if (living.isGliding() && target != null) {
                // the aura's own angle already leads a flying target
                wanted = target;
            } else {
                if (!living.isGliding() && mc.world != null && blocked(mc, aim)) {
                    aim = new Vec3d(living.getX(), box.maxY - 0.15, living.getZ());
                }
                wanted = angleTo(mc.player.getEyePos(), aim);
            }
        } else if (point != null) {
            wanted = angleTo(mc.player.getEyePos(), point);
        } else if (target != null) {
            wanted = target;
        } else {
            return current;
        }

        long now = System.currentTimeMillis();
        long elapsed = lastAt == 0L ? 5L : Math.max(1L, Math.min(50L, now - lastAt));
        lastAt = now;
        if (now - driftChangedAt >= 75L) {
            wantedYaw = random(-2.0F, 2.0F);
            wantedPitch = random(-1.5F, 1.5F);
            driftChangedAt = now;
        }
        float smoothing = MathHelper.clamp(elapsed / 50.0F, 0.05F, 0.5F);
        driftYaw = MathHelper.lerp(smoothing, driftYaw, wantedYaw);
        driftPitch = MathHelper.lerp(smoothing, driftPitch, wantedPitch);

        float yawDelta = MathHelper.wrapDegrees(wanted.getYaw() + driftYaw - current.getYaw());
        float pitchDelta = wanted.getPitch() + driftPitch - current.getPitch();
        float limit = 5.0F * Math.max(0.5F, elapsed / 4.166F);
        float yaw = current.getYaw() + MathHelper.clamp(yawDelta, -limit, limit);
        float pitch = current.getPitch() + MathHelper.clamp(pitchDelta, -limit, limit);
        double step = sensitivityStep(mc);
        if (step > 0.0) {
            yaw = (float) (yaw - (yaw - current.getYaw()) % step);
            pitch = (float) (pitch - (pitch - current.getPitch()) % step);
        }
        return new NEWAngle(yaw, MathHelper.clamp(pitch, -90.0F, 90.0F));
    }

    @Override
    public Vec3d randomValue() {
        return Vec3d.ZERO;
    }

    private static boolean blocked(MinecraftClient mc, Vec3d aim) {
        BlockHitResult hit = mc.world.raycast(new RaycastContext(mc.player.getEyePos(), aim,
                RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, mc.player));
        return hit.getType() == HitResult.Type.BLOCK;
    }

    private static NEWAngle angleTo(Vec3d from, Vec3d to) {
        double x = to.x - from.x;
        double y = to.y - from.y;
        double z = to.z - from.z;
        return new NEWAngle((float) (Math.toDegrees(Math.atan2(z, x)) - 90.0),
                (float) -Math.toDegrees(Math.atan2(y, Math.sqrt(x * x + z * z))));
    }

    private static float random(float min, float max) {
        return min + ThreadLocalRandom.current().nextFloat() * (max - min);
    }

    private static float sensitivityStep(MinecraftClient mc) {
        float sensitivity = mc.options.getMouseSensitivity().getValue().floatValue() * 0.6F + 0.2F;
        double cubed = sensitivity * sensitivity * sensitivity;
        boolean scoping = mc.options.getPerspective().isFirstPerson() && mc.player.isUsingSpyglass();
        return (float) ((scoping ? cubed : cubed * 8.0) * 0.15);
    }
}
