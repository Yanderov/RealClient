package realclient.module.impl.combat.newreleon.aura.back;

import net.minecraft.entity.Entity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import realclient.module.impl.combat.newreleon.aura.NEWAngle;
import realclient.module.impl.combat.newreleon.aura.NEWMathAngle;
import realclient.module.impl.combat.newreleon.aura.impl.NEWRotateConstructor;

public class NEWBackAngle extends NEWRotateConstructor {
    private final float speed;

    public NEWBackAngle(float speed) {
        super("UseBack");
        this.speed = MathHelper.clamp(speed, 0.05F, 1.0F);
    }

    @Override
    public NEWAngle limitAngleChange(NEWAngle currentAngle, NEWAngle targetAngle, Vec3d vec3d, Entity entity) {
        NEWAngle delta = NEWMathAngle.calculateDelta(currentAngle, targetAngle);
        float yawStep = delta.getYaw() * speed;
        float pitchStep = delta.getPitch() * speed;
        if (Math.abs(yawStep) < 0.01F) {
            yawStep = delta.getYaw();
        }
        if (Math.abs(pitchStep) < 0.01F) {
            pitchStep = delta.getPitch();
        }
        return new NEWAngle(currentAngle.getYaw() + yawStep, currentAngle.getPitch() + pitchStep);
    }

    @Override
    public Vec3d randomValue() {
        return Vec3d.ZERO;
    }
}
