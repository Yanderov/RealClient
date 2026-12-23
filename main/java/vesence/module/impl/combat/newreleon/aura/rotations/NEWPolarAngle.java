package vesence.module.impl.combat.newreleon.aura.rotations;

import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.Vec3d;
import vesence.module.impl.combat.newreleon.aura.NEWAngle;
import vesence.module.impl.combat.newreleon.aura.impl.NEWRotateConstructor;

/**
 * Polar rotation ported from ExoWare (decompiled): close to direct aim while
 * attackable, an idle sway around the real yaw otherwise, and a 3-tick downward
 * flick after every 100 attacks.
 */
public class NEWPolarAngle extends NEWRotateConstructor {

    private int attackCounter;
    private boolean prevCanAttack;
    private boolean flickActive;
    private int flickTicks;

    public NEWPolarAngle() {
        super("Polar");
    }

    @Override
    public NEWAngle limitAngleChange(NEWAngle currentAngle, NEWAngle targetAngle, Vec3d vec3d, Entity entity) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null) return targetAngle;
        boolean canAttack = client.player.getAttackCooldownProgress(0.0F) >= 1.0F;
        if (canAttack && !prevCanAttack) {
            attackCounter++;
            if (attackCounter >= 100 && !flickActive) {
                flickActive = true;
                flickTicks = 0;
                attackCounter = 0;
            }
        }
        prevCanAttack = canAttack;

        if (flickActive) {
            flickTicks++;
            NEWAngle result = NEWReallyWorldAngle.setSmooth(
                    currentAngle, currentAngle.getYaw(), -89.0F, 1.2F, 90.0F, 95.0F);
            if (flickTicks >= 3) flickActive = false;
            return result;
        }
        if (!canAttack) {
            float swayYaw = client.player.getYaw()
                    + (float) Math.sin(System.currentTimeMillis() / 110.0) * 65.0F;
            return NEWReallyWorldAngle.setSmooth(currentAngle, swayYaw, client.player.getPitch(),
                    1.2F, 60.0F, 18.0F);
        }
        return NEWReallyWorldAngle.setSmooth(currentAngle, targetAngle.getYaw(), targetAngle.getPitch(),
                0.9F, 360.0F, 360.0F);
    }

    @Override
    public Vec3d randomValue() {
        return Vec3d.ZERO;
    }
}
