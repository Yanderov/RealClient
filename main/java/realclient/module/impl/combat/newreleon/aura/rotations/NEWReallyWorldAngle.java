package realclient.module.impl.combat.newreleon.aura.rotations;

import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import realclient.module.impl.combat.newreleon.aura.NEWAngle;
import realclient.module.impl.combat.newreleon.aura.impl.NEWRotateConstructor;

/**
 * RW2 rotation: RealClient's ReallyWorld mode ported from the decompiled source.
 * Aims at the target's mid-eye point with a constant sin/cos micro-offset
 * (its formula uses a constant 1.0, not time), smoothed with smooth 0.85,
 * yaw step 60, pitch step 25 and GCD quantization (RotationController.setSmooth).
 */
public class NEWReallyWorldAngle extends NEWRotateConstructor {

    public NEWReallyWorldAngle() {
        super("RW2");
    }

    public static float mouseStep() {
        MinecraftClient client = MinecraftClient.getInstance();
        double sensitivity = client.options != null ? client.options.getMouseSensitivity().getValue() : 0.5D;
        float factor = (float) sensitivity * 0.6F + 0.2F;
        return factor * factor * factor * 8.0F * 0.15F;
    }

    /** RotationController.setSmooth exact math (deadband 1e-4, min step 1.0, GCD on the delta). */
    public static NEWAngle setSmooth(NEWAngle current, float targetYaw, float targetPitch,
                                     float smooth, float maxYawStep, float maxPitchStep) {
        float dYaw = MathHelper.wrapDegrees(targetYaw - current.getYaw());
        float dPitch = targetPitch - current.getPitch();
        float stepYaw = Math.abs(dYaw) < 0.0001F ? 0.0F : MathHelper.clamp(Math.abs(dYaw), 1.0F, maxYawStep);
        float stepPitch = Math.abs(dPitch) < 0.0001F ? 0.0F : MathHelper.clamp(Math.abs(dPitch), 1.0F, maxPitchStep);
        float ny = current.getYaw() + Math.signum(dYaw) * stepYaw * smooth;
        float np = MathHelper.clamp(current.getPitch() + Math.signum(dPitch) * stepPitch * smooth, -89.9F, 89.9F);
        float gcd = mouseStep();
        if (gcd > 0.0F) {
            ny -= (ny - current.getYaw()) % gcd;
            np -= (np - current.getPitch()) % gcd;
        }
        return new NEWAngle(ny, np);
    }

    @Override
    public NEWAngle limitAngleChange(NEWAngle currentAngle, NEWAngle targetAngle, Vec3d vec3d, Entity entity) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (entity == null || client.player == null) {
            return setSmooth(currentAngle, targetAngle.getYaw(), targetAngle.getPitch(), 0.85F, 60.0F, 25.0F);
        }
        double dx = entity.getX() - client.player.getX();
        double dy = entity.getY() + entity.getEyeHeight(entity.getPose()) * 0.5
                - (client.player.getY() + client.player.getEyeHeight(client.player.getPose()));
        double dz = entity.getZ() - client.player.getZ();
        float yaw0 = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0);
        float pitch0 = (float) -Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz)));
        // Constant micro-offsets from the original (its "i = 1.0f" is a constant, not time).
        float j = (float) (Math.sin(1.0) * 0.35 + Math.sin(0.5) * 0.15);
        float k = (float) (Math.cos(1.1) * 0.25 + Math.cos(0.35) * 0.12);
        return setSmooth(currentAngle, yaw0 + j, MathHelper.clamp(pitch0 + k, -89.9F, 89.9F),
                0.85F, 60.0F, 25.0F);
    }

    @Override
    public Vec3d randomValue() {
        return Vec3d.ZERO;
    }
}
