package vesence.module.impl.combat.newreleon.aura.rotations;

import net.minecraft.entity.Entity;
import net.minecraft.util.math.Vec3d;
import vesence.module.impl.combat.newreleon.NEWAttackAura;
import vesence.module.impl.combat.newreleon.aura.NEWAngle;
import vesence.module.impl.combat.newreleon.aura.NEWMathAngle;
import vesence.module.impl.combat.newreleon.aura.attack.NEWStrikeManager;
import vesence.module.impl.combat.newreleon.aura.attack.NEWStrikerConstructor;
import vesence.module.impl.combat.newreleon.aura.impl.NEWRotateConstructor;
import vesence.module.impl.combat.newreleon.aura.target.NEWRaycastAngle;
import vesence.module.impl.combat.newreleon.aura.util.NEWMathUtils;

public class NEWMatrixAngle extends NEWRotateConstructor {
    public NEWMatrixAngle() {
        super("Matrix");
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
        NEWAngle angleDelta = NEWMathAngle.calculateDelta(currentAngle, targetAngle);
        float yawDelta = angleDelta.getYaw();
        float pitchDelta = angleDelta.getPitch();
        float rotationDifference = (float) Math.hypot(Math.abs(yawDelta), Math.abs(pitchDelta));
        if (rotationDifference < 0.0001F) {
            rotationDifference = 0.0001F;
        }
        boolean shouldAttack = entity != null && attackHandler.canAttack(config, 2);
        boolean shouldAttack2 = entity != null && attackHandler.canAttack(config, 0);
        boolean shouldAttack3 = entity != null && attackHandler.canAttack(config, 5);
        boolean rayTrace = entity != null && NEWRaycastAngle.rayTrace(aura.attackDistance(), config.getBox());
        float straightLineYaw = Math.abs(yawDelta / rotationDifference) * (shouldAttack2 ? 100 : NEWMathUtils.getRandom(25, 50));
        float straightLinePitch = Math.abs(pitchDelta / rotationDifference) * (shouldAttack2 ? 100 : NEWMathUtils.getRandom(5, 25));
        if (!attackHandler.getAttackTimer().finished(NEWMathUtils.getRandom(0, 300))) {
            straightLinePitch = -4;
            straightLineYaw = -4;
        }
        float jitterY = shouldAttack3 ? (!rayTrace && shouldAttack ? 0 : NEWMathUtils.getRandom(3, -3)) : 0;
        float jitterX = shouldAttack3 ? (!rayTrace && shouldAttack ? 0 : NEWMathUtils.getRandom(3, -3)) : 0;
        return new NEWAngle(
                currentAngle.getYaw() + Math.min(Math.max(yawDelta, -straightLineYaw), straightLineYaw) + jitterX,
                currentAngle.getPitch() + Math.min(Math.max(pitchDelta, -straightLinePitch), straightLinePitch) + jitterY
        );
    }

    @Override
    public Vec3d randomValue() {
        return Vec3d.ZERO;
    }
}
