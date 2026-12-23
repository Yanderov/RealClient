package realclient.module.impl.combat.newreleon.aura.rotations;

import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import realclient.module.impl.combat.newreleon.aura.NEWAngle;
import realclient.module.impl.combat.newreleon.aura.NEWMathAngle;
import realclient.module.impl.combat.newreleon.aura.impl.NEWRotateConstructor;

/**
 * Silent Aura rotation "Плавный" (Smooth): every tick the head is turned straight onto the aim point, the turn being
 * quantised to the mouse step (GCD of the current sensitivity) the way a real mouse movement would be:
 * {@code newAngle = current + (delta - delta % mouseStep)}.
 */
public class NEWSmoothAngle extends NEWRotateConstructor {
    public NEWSmoothAngle() {
        this("Smooth");
    }

    protected NEWSmoothAngle(String name) {
        super(name);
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
        float step = Math.max(1.0E-4F, mouseStep());
        float yawDelta = delta.getYaw();
        float pitchDelta = delta.getPitch();
        float yaw = currentAngle.getYaw() + (yawDelta - yawDelta % step);
        float pitch = MathHelper.clamp(currentAngle.getPitch() + (pitchDelta - pitchDelta % step), -90.0F, 90.0F);
        return new NEWAngle(yaw, pitch);
    }

    @Override
    public Vec3d randomValue() {
        return Vec3d.ZERO;
    }
}
