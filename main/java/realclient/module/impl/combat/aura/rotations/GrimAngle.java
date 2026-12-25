package realclient.module.impl.combat.aura.rotations;

import net.minecraft.entity.Entity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import realclient.module.impl.combat.aura.AttackAura;
import realclient.module.impl.combat.aura.Angle;
import realclient.module.impl.combat.aura.attack.StrikeManager;
import realclient.module.impl.combat.aura.attack.StrikerConstructor;
import realclient.module.impl.combat.aura.impl.RotateConstructor;
import realclient.module.impl.combat.aura.target.RaycastAngle;
import realclient.module.impl.combat.aura.util.MathUtils;

/**
 * Grim rotation ported from Nursultan (class11103): when the attack is ready and the
 * current ray already hits the target, snap exactly onto the aim angle; when the ray
 * misses, stay on the current angle; between attacks, idle micro-jitter (yaw += 7..13,
 * pitch opposite the aim delta by the same amount) shortly after a hit instead of
 * holding a locked snap angle.
 */
public class GrimAngle extends RotateConstructor {
    public GrimAngle() {
        super("Grim");
    }

    @Override
    public Angle limitAngleChange(Angle currentAngle, Angle targetAngle, Vec3d vec3d, Entity entity) {
        AttackAura aura = AttackAura.getInstance();
        if (aura == null) {
            return currentAngle;
        }
        StrikeManager attackHandler = aura.getAttackHandlerRaw();
        if (attackHandler == null) {
            return currentAngle;
        }
        StrikerConstructor.NEWAttackPerpetratorConfigurable config = aura.getConfig();
        boolean attacking = entity != null && attackHandler.canAttack(config, 0);
        if (!attacking) {
            if (!attackHandler.getAttackTimer().finished(400L)) {
                float jitter = MathUtils.getRandom(7.0F, 13.0F);
                float pitchDelta = targetAngle.getPitch() - currentAngle.getPitch();
                float pitchJitter = pitchDelta > 0.0F ? -jitter : jitter;
                return new Angle(
                        currentAngle.getYaw() + jitter,
                        MathHelper.clamp(currentAngle.getPitch() + pitchJitter, -90.0F, 90.0F));
            }
            return currentAngle;
        }
        boolean rayTrace = RaycastAngle.rayTrace(aura.attackDistance(), config.getBox());
        if (!rayTrace) {
            return currentAngle;
        }
        return new Angle(targetAngle.getYaw(),
                MathHelper.clamp(targetAngle.getPitch(), -90.0F, 90.0F));
    }

    @Override
    public Vec3d randomValue() {
        return Vec3d.ZERO;
    }
}
