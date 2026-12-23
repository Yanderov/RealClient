package vesence.module.impl.combat.newreleon.aura.rotations;

import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.Vec3d;
import vesence.module.impl.combat.newreleon.aura.NEWAngle;
import vesence.module.impl.combat.newreleon.aura.impl.NEWRotateConstructor;

/** NoRotation: rotation is released back to the real camera angles every tick. */
public class NEWNoRotationAngle extends NEWRotateConstructor {

    public NEWNoRotationAngle() {
        super("NoRotation");
    }

    @Override
    public NEWAngle limitAngleChange(NEWAngle currentAngle, NEWAngle targetAngle, Vec3d vec3d, Entity entity) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null) return currentAngle;
        return new NEWAngle(client.player.getYaw(), client.player.getPitch());
    }

    @Override
    public Vec3d randomValue() {
        return Vec3d.ZERO;
    }
}
