package vesence.module.impl.combat.newreleon.aura.rotations;

import net.minecraft.entity.Entity;
import net.minecraft.util.math.Vec3d;
import vesence.module.impl.combat.newreleon.aura.NEWAngle;
import vesence.module.impl.combat.newreleon.aura.impl.NEWRotateConstructor;

/**
 * Direct-set rotation (ExoWare LonyGrief / HvH): the computed target angle is
 * applied as-is, no smoothing or GCD.
 */
public class NEWDirectAngle extends NEWRotateConstructor {

    public NEWDirectAngle(String name) {
        super(name);
    }

    @Override
    public NEWAngle limitAngleChange(NEWAngle currentAngle, NEWAngle targetAngle, Vec3d vec3d, Entity entity) {
        return targetAngle;
    }

    @Override
    public Vec3d randomValue() {
        return Vec3d.ZERO;
    }
}
