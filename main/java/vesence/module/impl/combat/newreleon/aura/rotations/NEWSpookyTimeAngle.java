package vesence.module.impl.combat.newreleon.aura.rotations;

import java.util.Random;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import vesence.module.impl.combat.newreleon.aura.NEWAngle;
import vesence.module.impl.combat.newreleon.aura.impl.NEWRotateConstructor;

/**
 * SpookyTime rotation ported from ExoWare (decompiled): aims at a slowly
 * wandering fractional point inside the target box, with layered fast/slow
 * noise and a ramped smooth step (0.9, 50/45 scaled by speed multiplier and lock ramp).
 */
public class NEWSpookyTimeAngle extends NEWRotateConstructor {

    private final Random random = new Random();
    private float fracX = 0.5F;
    private float fracY = 0.92F;
    private float fracZ = 0.3F;
    private float targetFracX = 0.5F;
    private float targetFracY = 0.92F;
    private float targetFracZ = 0.5F;
    private int lastTargetId = Integer.MIN_VALUE;
    private long lockTime;
    private long nextReroll;
    private long nextSpeed;
    private float fastYaw;
    private float fastPitch;
    private float slowYaw;
    private float slowPitch;
    private float speedMul = 1.0F;

    public NEWSpookyTimeAngle() {
        super("SpookyTime");
    }

    @Override
    public NEWAngle limitAngleChange(NEWAngle currentAngle, NEWAngle targetAngle, Vec3d vec3d, Entity entity) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (entity == null || client.player == null) return targetAngle;
        long now = System.currentTimeMillis();
        if (entity.getId() != lastTargetId) {
            lastTargetId = entity.getId();
            lockTime = now;
        }
        if (now >= nextReroll) {
            targetFracY = 0.5F + random.nextFloat() * 0.22F;
            targetFracX = 0.35F + random.nextFloat() * 0.3F;
            targetFracZ = 0.25F + random.nextFloat() * 0.2F;
            nextReroll = now + 700L + random.nextInt(800);
        }
        fracX += (targetFracX - fracX) * 0.06F;
        fracY += (targetFracY - fracY) * 0.06F;
        fracZ += (targetFracZ - fracZ) * 0.06F;

        Box box = entity.getBoundingBox();
        Vec3d point = new Vec3d(
                MathHelper.lerp(fracX, box.minX, box.maxX),
                MathHelper.lerp(fracY, box.minY, box.maxY),
                MathHelper.lerp(fracZ, box.minZ, box.maxZ));
        Vec3d eye = client.player.getEyePos();
        double dx = point.x - eye.x;
        double dy = point.y - eye.y;
        double dz = point.z - eye.z;
        float yaw0 = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0);
        float pitch0 = MathHelper.clamp(
                (float) -Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz))), -89.9F, 89.9F);

        fastYaw = MathHelper.clamp(fastYaw * 0.9F + (random.nextFloat() - 0.5F) * 0.4F, -1.2F, 1.2F);
        fastPitch = MathHelper.clamp(fastPitch * 0.92F + (random.nextFloat() - 0.5F) * 0.12F, -0.4F, 0.4F);
        slowYaw = MathHelper.clamp(slowYaw * 0.99F + (random.nextFloat() - 0.5F) * 0.12F, -2.0F, 2.0F);
        slowPitch = MathHelper.clamp(slowPitch * 0.99F + (random.nextFloat() - 0.5F) * 0.04F, -0.6F, 0.6F);

        if (now >= nextSpeed) {
            speedMul = 0.7F + random.nextFloat() * 0.3F;
            nextSpeed = now + 500L + random.nextInt(800);
        }
        float ramp = MathHelper.clamp((now - lockTime) / 450.0F, 0.15F, 1.0F);
        float yaw = yaw0 + fastYaw + slowYaw;
        float pitch = MathHelper.clamp(pitch0 + fastPitch + slowPitch, -89.9F, 89.9F);
        return NEWReallyWorldAngle.setSmooth(currentAngle, yaw, pitch,
                0.9F, 50.0F * speedMul * ramp, 45.0F * speedMul * ramp);
    }

    @Override
    public Vec3d randomValue() {
        return Vec3d.ZERO;
    }
}
