package realclient.module.impl.combat.aura.rotations;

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
import realclient.module.impl.combat.aura.Angle;
import realclient.module.impl.combat.aura.impl.RotateConstructor;

/** Verbatim Yarn port of jar NEWReallyWorldAngle: drift + 5deg/tick limit + GCD step. */
public final class ReallyWorldAngle extends RotateConstructor {
    private static float driftYaw;
    private static float driftPitch;
    private static float wantedYaw;
    private static float wantedPitch;
    private static long driftChangedAt;
    private static long lastAt;

    public ReallyWorldAngle() {
        super("ReallyWorld");
    }

    @Override
    public Angle limitAngleChange(Angle current, Angle target, Vec3d point, Entity entity) {
        Angle wanted;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null) {
            return target;
        }
        if (current == null) {
            current = new Angle(mc.player.getYaw(), mc.player.getPitch());
        }
        if (entity instanceof LivingEntity) {
            LivingEntity living = (LivingEntity) entity;
            Box box = living.getBoundingBox();
            Vec3d center = box.getCenter();
            Vec3d aim = new Vec3d(center.x, MathHelper.clamp(center.y + 0.3, box.minY + 0.1, box.maxY - 0.1), center.z);
            if (living.isGliding() && target != null) {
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
            wantedYaw = random(-2.0f, 2.0f);
            wantedPitch = random(-1.5f, 1.5f);
            driftChangedAt = now;
        }
        float smoothing = MathHelper.clamp((float) elapsed / 50.0f, 0.05f, 0.5f);
        driftYaw = MathHelper.lerp(smoothing, driftYaw, wantedYaw);
        driftPitch = MathHelper.lerp(smoothing, driftPitch, wantedPitch);
        float yawDelta = MathHelper.wrapDegrees(wanted.getYaw() + driftYaw - current.getYaw());
        float pitchDelta = wanted.getPitch() + driftPitch - current.getPitch();
        float limit = 5.0f * Math.max(0.5f, (float) elapsed / 4.166f);
        float yaw = current.getYaw() + MathHelper.clamp(yawDelta, -limit, limit);
        float pitch = current.getPitch() + MathHelper.clamp(pitchDelta, -limit, limit);
        double step = sensitivityStep(mc);
        if (step > 0.0) {
            yaw = (float) ((double) yaw - (double) (yaw - current.getYaw()) % step);
            pitch = (float) ((double) pitch - (double) (pitch - current.getPitch()) % step);
        }
        return new Angle(yaw, MathHelper.clamp(pitch, -90.0f, 90.0f));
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

    private static Angle angleTo(Vec3d from, Vec3d to) {
        double x = to.x - from.x;
        double y = to.y - from.y;
        double z = to.z - from.z;
        return new Angle((float) (Math.toDegrees(Math.atan2(z, x)) - 90.0), (float) (-Math.toDegrees(Math.atan2(y, Math.sqrt(x * x + z * z)))));
    }

    private static float random(float min, float max) {
        return min + ThreadLocalRandom.current().nextFloat() * (max - min);
    }

    private static float sensitivityStep(MinecraftClient mc) {
        float sensitivity = (float) (mc.options.getMouseSensitivity().getValue() * 0.6f + 0.2f);
        double cubed = sensitivity * sensitivity * sensitivity;
        boolean scoping = mc.options.getPerspective().isFirstPerson() && mc.player.isUsingItem();
        return (float) ((scoping ? cubed : cubed * 8.0) * 0.15);
    }
}
