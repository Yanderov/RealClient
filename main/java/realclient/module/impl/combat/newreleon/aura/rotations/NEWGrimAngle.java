package realclient.module.impl.combat.newreleon.aura.rotations;

import net.minecraft.entity.Entity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import realclient.module.impl.combat.newreleon.NEWAttackAura;
import realclient.module.impl.combat.newreleon.aura.NEWAngle;
import realclient.module.impl.combat.newreleon.aura.attack.NEWStrikeManager;
import realclient.module.impl.combat.newreleon.aura.attack.NEWStrikerConstructor;
import realclient.module.impl.combat.newreleon.aura.impl.NEWRotateConstructor;
import realclient.module.impl.combat.newreleon.aura.target.NEWRaycastAngle;
import realclient.module.impl.combat.newreleon.aura.util.NEWMathUtils;

/**
 * Grim rotation ported from Nursultan (class11103): when the attack is ready and the
 * current ray already hits the target, snap exactly onto the aim angle; when the ray
 * misses, stay on the current angle; between attacks, idle micro-jitter (yaw += 7..13,
 * pitch opposite the aim delta by the same amount) shortly after a hit instead of
 * holding a locked snap angle.
 */
public class NEWGrimAngle extends NEWRotateConstructor {
    public NEWGrimAngle() {
        super("Grim");
    }

    @Override
    public NEWAngle limitAngleChange(NEWAngle currentAngle, NEWAngle targetAngle, Vec3d vec3d, Entity entity) {
        NEWAttackAura aura = NEWAttackAura.getInstance();
        if (aura == null) {
            return currentAngle;
        }
        NEWStrikeManager attackHandler = aura.getAttackHandlerRaw();
        if (attackHandler == null) {
            return currentAngle;
        }
        NEWStrikerConstructor.NEWAttackPerpetratorConfigurable config = aura.getConfig();
        boolean attacking = entity != null && attackHandler.canAttack(config, 0);
        if (!attacking) {
            if (!attackHandler.getAttackTimer().finished(400L)) {
                float jitter = NEWMathUtils.getRandom(7.0F, 13.0F);
                float pitchDelta = targetAngle.getPitch() - currentAngle.getPitch();
                float pitchJitter = pitchDelta > 0.0F ? -jitter : jitter;
                return new NEWAngle(
                        currentAngle.getYaw() + jitter,
                        MathHelper.clamp(currentAngle.getPitch() + pitchJitter, -90.0F, 90.0F));
            }
            return currentAngle;
        }
        boolean rayTrace = NEWRaycastAngle.rayTrace(aura.attackDistance(), config.getBox());
        if (!rayTrace) {
            return currentAngle;
        }
        return new NEWAngle(targetAngle.getYaw(),
                MathHelper.clamp(targetAngle.getPitch(), -90.0F, 90.0F));
    }

    @Override
    public Vec3d randomValue() {
        return Vec3d.ZERO;
    }
}
