package realclient.module.impl.combat.newreleon.aura.impl;

import net.minecraft.entity.Entity;
import net.minecraft.util.math.Vec3d;
import realclient.module.impl.combat.newreleon.aura.NEWAngle;
import realclient.module.impl.combat.newreleon.aura.NEWMathAngle;

public class NEWLinearConstructor extends NEWRotateConstructor {
    public static final NEWLinearConstructor INSTANCE = new NEWLinearConstructor();

    public NEWLinearConstructor() {
        super("Linear");
    }

    @Override
    public NEWAngle limitAngleChange(NEWAngle currentAngle, NEWAngle targetAngle, Vec3d vec3d, Entity entity) {
        NEWAngle angleDelta = NEWMathAngle.calculateDelta(currentAngle, targetAngle);
        float yawDelta = angleDelta.getYaw();
        float pitchDelta = angleDelta.getPitch();
        float rotationDifference = (float) Math.hypot(yawDelta, pitchDelta);
        if (rotationDifference < 1.0E-4F) {
            rotationDifference = 1.0E-4F;
        }
        float straightLineYaw = Math.abs(yawDelta / rotationDifference) * 360.0F;
        float straightLinePitch = Math.abs(pitchDelta / rotationDifference) * 360.0F;
        return new NEWAngle(
                currentAngle.getYaw() + Math.min(Math.max(yawDelta, -straightLineYaw), straightLineYaw),
                currentAngle.getPitch() + Math.min(Math.max(pitchDelta, -straightLinePitch), straightLinePitch)
        );
    }

    @Override
    public Vec3d randomValue() {
        return Vec3d.ZERO;
    }
}
