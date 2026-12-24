package realclient.module.impl.combat.aura.rotations;

import net.minecraft.entity.Entity;
import net.minecraft.util.math.Vec3d;
import realclient.module.impl.combat.aura.Angle;
import realclient.module.impl.combat.aura.impl.RotateConstructor;

/**
 * Dimasik "Снапы" rotation: while snapping, the head is turned straight onto the aim
 * point (one-tick snap, GCD-quantised). The snap window itself (Тики снапов) is driven by
 * AttackAura, which only feeds a rotation task to AngleConnection during the window.
 */
public final class SnapAngle extends RotateConstructor {
    public SnapAngle() {
        super("Снапы");
    }

    @Override
    public Angle limitAngleChange(Angle currentAngle, Angle targetAngle, Vec3d vec3d, Entity entity) {
        float step = Math.max(1.0E-4F, (float) realclient.module.impl.combat.aura.util.SensitivityGcd.estimate() * 0.15F);
        float yawDelta = targetAngle.getYaw() - currentAngle.getYaw();
        // wrap yaw delta to [-180, 180)
        yawDelta = yawDelta - (float) Math.floor((yawDelta + 180.0) / 360.0) * 360.0F;
        float pitchDelta = targetAngle.getPitch() - currentAngle.getPitch();
        float yaw = currentAngle.getYaw() + Math.round(yawDelta / step) * step;
        float pitch = currentAngle.getPitch() + Math.round(pitchDelta / step) * step;
        pitch = Math.max(-90.0F, Math.min(90.0F, pitch));
        return new Angle(yaw, pitch);
    }

    @Override
    public Vec3d randomValue() {
        return Vec3d.ZERO;
    }
}
