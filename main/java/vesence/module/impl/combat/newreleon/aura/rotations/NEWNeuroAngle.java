package vesence.module.impl.combat.newreleon.aura.rotations;

import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import vesence.module.impl.combat.newreleon.aura.NEWAngle;
import vesence.module.impl.combat.newreleon.aura.NEWMathAngle;
import vesence.module.impl.combat.newreleon.aura.impl.NEWRotateConstructor;

/**
 * Neuro rotation ported from ExoWare's ReallyWorld rotation (RotationController.setSmooth
 * with smooth 1.2, max yaw step 180, max pitch step 15, GCD quantization): the step is
 * at least 1 degree toward the target and at most the cap, scaled by 1.2, then snapped
 * to the mouse-sensitivity GCD grid.
 */
public class NEWNeuroAngle extends NEWRotateConstructor {
    public NEWNeuroAngle() {
        super("Neuro");
    }

    private static float mouseStep() {
        MinecraftClient client = MinecraftClient.getInstance();
        double sensitivity = client.options != null ? client.options.getMouseSensitivity().getValue() : 0.5D;
        float factor = (float) sensitivity * 0.6F + 0.2F;
        return factor * factor * factor * 8.0F * 0.15F;
    }

    @Override
    public NEWAngle limitAngleChange(NEWAngle currentAngle, NEWAngle targetAngle, Vec3d vec3d, Entity entity) {
        NEWAngle delta = NEWMathAngle.calculateDelta(currentAngle, targetAngle);
        float dYaw = delta.getYaw();
        float dPitch = delta.getPitch();

        float stepYaw = Math.min(Math.max(Math.abs(dYaw), 1.0F), 180.0F);
        float stepPitch = Math.min(Math.max(Math.abs(dPitch), 1.0F), 15.0F);

        float ny = currentAngle.getYaw() + (dYaw > 0.0F ? stepYaw : -stepYaw) * 1.2F;
        float np = MathHelper.clamp(currentAngle.getPitch() + (dPitch > 0.0F ? stepPitch : -stepPitch) * 1.2F, -89.9F, 89.9F);

        float gcd = mouseStep();
        if (gcd > 0.0F) {
            ny -= (ny - currentAngle.getYaw()) % gcd;
            np -= (np - currentAngle.getPitch()) % gcd;
        }
        return new NEWAngle(ny, np);
    }

    @Override
    public Vec3d randomValue() {
        return Vec3d.ZERO;
    }
}
