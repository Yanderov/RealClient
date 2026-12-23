package realclient.module.impl.combat.newreleon.aura.impl;

import net.minecraft.entity.Entity;
import net.minecraft.util.math.Vec3d;
import realclient.module.impl.combat.newreleon.aura.NEWAngle;

public abstract class NEWRotateConstructor {
    private final String name;

    protected NEWRotateConstructor(String name) {
        this.name = name;
    }

    public String getName() {
        return name;
    }

    public NEWAngle limitAngleChange(NEWAngle currentAngle, NEWAngle targetAngle) {
        return limitAngleChange(currentAngle, targetAngle, null, null);
    }

    public NEWAngle limitAngleChange(NEWAngle currentAngle, NEWAngle targetAngle, Vec3d vec3d) {
        return limitAngleChange(currentAngle, targetAngle, vec3d, null);
    }

    public abstract NEWAngle limitAngleChange(NEWAngle currentAngle, NEWAngle targetAngle, Vec3d vec3d, Entity entity);

    public abstract Vec3d randomValue();
}
