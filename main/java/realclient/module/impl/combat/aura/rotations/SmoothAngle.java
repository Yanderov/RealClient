package realclient.module.impl.combat.aura.rotations;

import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import realclient.module.impl.combat.aura.Angle;
import realclient.module.impl.combat.aura.MathAngle;
import realclient.module.impl.combat.aura.impl.RotateConstructor;

/**
 * Dimasik "Плавная" rotation (SmoothRotationModeState port): every tick the head is turned
 * onto the aim point, quantised to the mouse GCD step, with the source's random
 * ±3° jitter when not yet "enabled" ({@code derive(3.0F)}).
 */
public class SmoothAngle extends RotateConstructor {
    public SmoothAngle() {
        this("Плавная");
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
        // Source SmoothRotationModeState: proportional 360 cap + random jitter, then
        // SensitivityMustBeState quantisation. enabledLast is always false here, so the
        // ±3° derive() jitter of MinecraftAccess applies.
        java.util.Random random = new java.util.Random();
        float jitterYaw = (random.nextFloat() * 2.0F - 1.0F) * 3.0F;
        float jitterPitch = (random.nextFloat() * 2.0F - 1.0F) * 3.0F;
        float yawDelta = delta.getYaw();
        float pitchDelta = delta.getPitch();
        float yawCap = 360.0F * (float) Math.abs(yawDelta / Math.max(1.0E-4F, (float) Math.hypot(yawDelta, pitchDelta)));
        float pitchCap = 360.0F * (float) Math.abs(pitchDelta / Math.max(1.0E-4F, (float) Math.hypot(yawDelta, pitchDelta)));
        float yawStep = MathHelper.clamp(yawDelta, -yawCap, yawCap);
        float pitchStep = MathHelper.clamp(pitchDelta, -pitchCap, pitchCap);
        float yaw = currentAngle.getYaw() + (yawStep - yawStep % step) + jitterYaw;
        float pitch = currentAngle.getPitch() + (pitchStep - pitchStep % step) + jitterPitch;
        yaw = Math.round(yaw / step) * step;
        pitch = Math.round(pitch / step) * step;
        return new Angle(yaw, MathHelper.clamp(pitch, -90.0F, 90.0F));
    }

    @Override
    public Vec3d randomValue() {
        return Vec3d.ZERO;
    }
}
