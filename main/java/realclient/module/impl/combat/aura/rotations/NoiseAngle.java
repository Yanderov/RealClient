package realclient.module.impl.combat.aura.rotations;

import net.minecraft.entity.Entity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import realclient.module.impl.combat.aura.AttackAura;
import realclient.module.impl.combat.aura.Angle;
import realclient.module.impl.combat.aura.MathAngle;
import realclient.module.impl.combat.aura.attack.StrikeManager;
import realclient.module.impl.combat.aura.attack.StrikerConstructor;
import realclient.module.impl.combat.aura.impl.RotateConstructor;
import realclient.module.impl.combat.aura.util.MathUtils;

/**
 * Noise rotation ported from Nursultan (class11071): the aim delta is soft-clamped
 * through tanh (yaw max 45°, pitch max 5° per tick), plus random noise while not
 * attacking (yaw ±5°, pitch ±1°). Smooth, human-like approach without hard caps.
 */
public class NoiseAngle extends RotateConstructor {
    public NoiseAngle() {
        super("Noise");
    }

    private static float softClamp(float delta, float max) {
        return (float) (max * Math.tanh(delta / max));
    }

    @Override
    public Angle limitAngleChange(Angle currentAngle, Angle targetAngle, Vec3d vec3d, Entity entity) {
        AttackAura aura = AttackAura.getInstance();
        StrikeManager attackHandler = aura != null ? aura.getAttackHandlerRaw() : null;
        boolean attacking = entity != null && attackHandler != null
                && attackHandler.canAttack(aura.getConfig(), 0);
        Angle delta = MathAngle.calculateDelta(currentAngle, targetAngle);
        float yaw = softClamp(delta.getYaw(), 45.0F);
        float pitch = softClamp(delta.getPitch(), 5.0F);
        if (!attacking) {
            yaw += MathUtils.getRandom(-5.0F, 5.0F);
            pitch += MathUtils.getRandom(-1.0F, 1.0F);
        }
        return new Angle(
                currentAngle.getYaw() + yaw,
                MathHelper.clamp(currentAngle.getPitch() + pitch, -90.0F, 90.0F));
    }

    @Override
    public Vec3d randomValue() {
        return Vec3d.ZERO;
    }
}
