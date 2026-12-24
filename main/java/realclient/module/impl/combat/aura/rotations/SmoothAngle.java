package realclient.module.impl.combat.aura.rotations;

import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import realclient.module.impl.combat.aura.Angle;
import realclient.module.impl.combat.aura.MathAngle;
import realclient.module.impl.combat.aura.impl.RotateConstructor;

/**
 * Silentrot Aura rotation "Плавный" (Smooth): every tick the head is turned straight onto the aim point, the turn being
 * quantised to the mouse step (GCD of the current sensitivity) the way a real mouse movement would be:
 * {@code newAngle = current + (delta - delta % mouseStep)}.
 */
public class SmoothAngle extends RotateConstructor {
    public SmoothAngle() {
        this("Smooth");
    }

    protected SmoothAngle(String name) {
        super(name);
    }

    private static float mouseStep() {
        MinecraftClient client = MinecraftClient.getInstance();
        double sensitivity = client.options != null ? client.options.getMouseSensitivity().getValue() : 0.5D;
        float factor = (float) sensitivity * 0.6F + 0.2F;
        return factor * factor * factor * 8.0F * 0.15F;
    }

    @Override
    public Angle limitAngleChange(Angle currentAngle, Angle targetAngle, Vec3d vec3d, Entity entity) {
        Angle delta = MathAngle.calculateDelta(currentAngle, targetAngle);
        float step = Math.max(1.0E-4F, mouseStep());
        float yawDelta = delta.getYaw();
        float pitchDelta = delta.getPitch();
        float yaw = currentAngle.getYaw() + (yawDelta - yawDelta % step);
        float pitch = MathHelper.clamp(currentAngle.getPitch() + (pitchDelta - pitchDelta % step), -90.0F, 90.0F);
        return new Angle(yaw, pitch);
    }

    @Override
    public Vec3d randomValue() {
        return Vec3d.ZERO;
    }
}
