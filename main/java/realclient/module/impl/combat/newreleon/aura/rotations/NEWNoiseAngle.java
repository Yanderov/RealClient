package realclient.module.impl.combat.newreleon.aura.rotations;

import net.minecraft.entity.Entity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import realclient.module.impl.combat.newreleon.NEWAttackAura;
import realclient.module.impl.combat.newreleon.aura.NEWAngle;
import realclient.module.impl.combat.newreleon.aura.NEWMathAngle;
import realclient.module.impl.combat.newreleon.aura.attack.NEWStrikeManager;
import realclient.module.impl.combat.newreleon.aura.attack.NEWStrikerConstructor;
import realclient.module.impl.combat.newreleon.aura.impl.NEWRotateConstructor;
import realclient.module.impl.combat.newreleon.aura.util.NEWMathUtils;

/**
 * Noise rotation ported from Nursultan (class11071): the aim delta is soft-clamped
 * through tanh (yaw max 45°, pitch max 5° per tick), plus random noise while not
 * attacking (yaw ±5°, pitch ±1°). Smooth, human-like approach without hard caps.
 */
public class NEWNoiseAngle extends NEWRotateConstructor {
    public NEWNoiseAngle() {
        super("Noise");
    }

    private static float softClamp(float delta, float max) {
        return (float) (max * Math.tanh(delta / max));
    }

    @Override
    public NEWAngle limitAngleChange(NEWAngle currentAngle, NEWAngle targetAngle, Vec3d vec3d, Entity entity) {
        NEWAttackAura aura = NEWAttackAura.getInstance();
        NEWStrikeManager attackHandler = aura != null ? aura.getAttackHandlerRaw() : null;
        boolean attacking = entity != null && attackHandler != null
                && attackHandler.canAttack(aura.getConfig(), 0);
        NEWAngle delta = NEWMathAngle.calculateDelta(currentAngle, targetAngle);
        float yaw = softClamp(delta.getYaw(), 45.0F);
        float pitch = softClamp(delta.getPitch(), 5.0F);
        if (!attacking) {
            yaw += NEWMathUtils.getRandom(-5.0F, 5.0F);
            pitch += NEWMathUtils.getRandom(-1.0F, 1.0F);
        }
        return new NEWAngle(
                currentAngle.getYaw() + yaw,
                MathHelper.clamp(currentAngle.getPitch() + pitch, -90.0F, 90.0F));
    }

    @Override
    public Vec3d randomValue() {
        return Vec3d.ZERO;
    }
}
