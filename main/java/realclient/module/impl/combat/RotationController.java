package realclient.module.impl.combat;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import realclient.module.api.Module;
import realclient.module.impl.combat.aura.AngleConfig;
import realclient.module.impl.combat.aura.AngleConnection;
import realclient.module.impl.combat.aura.MathAngle;
import realclient.module.impl.combat.aura.util.TaskPriority;

/**
 * Thin adapter over RealClient's AngleConnection rotation pipeline, replacing
 * Dimasik's RotationController (arbitration map + RotationModeImpl). Ownership
 * is tracked locally: the most recent module that requested a rotation owns it
 * until refresh() is called. {@link #isValid(Module)} mirrors the source's
 * "my query is the currently active rotation" check.
 */
@Environment(EnvType.CLIENT)
public final class RotationController {
    private static final RotationController INSTANCE = new RotationController();

    private Module currentOwner;
    private Object currentOwnerKey;
    private float lastYaw;
    private float lastPitch;

    private RotationController() {
    }

    public static RotationController getINSTANCE() {
        return INSTANCE;
    }

    /** Request silent rotation toward {@code hitVec} from the player's eyes. */
    public boolean isValidVec(Module owner, Vec3d hitVec) {
        return isValidVec(owner, hitVec, 35);
    }

    public boolean isValidVec(Module owner, Vec3d hitVec, Object ownerKey) {
        return isValidVec(owner, hitVec, 35, ownerKey);
    }

    public boolean isValidVec(Module owner, Vec3d hitVec, int ticks) {
        return isValidVec(owner, hitVec, ticks, owner);
    }

    public boolean isValidVec(Module owner, Vec3d hitVec, int ticks, Object ownerKey) {
        if (owner == null || hitVec == null) {
            return false;
        }
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null) {
            return false;
        }
        var angle = MathAngle.fromTo(mc.player.getEyePos(), hitVec);
        AngleConnection.INSTANCE.rotateTo(angle, 2, AngleConfig.DEFAULT, TaskPriority.MODULE_OVERRIDE, owner);
        this.currentOwner = owner;
        this.currentOwnerKey = ownerKey;
        this.lastYaw = angle.getYaw();
        this.lastPitch = angle.getPitch();
        return true;
    }

    /**
     * Set the motion-event yaw/pitch toward {@code hitVec} (source interpolateVec).
     * Requires prior ownership (isValidVec); applies GCD snapping against the
     * event's current angles and records the result as the last request.
     */
    public boolean interpolateVec(Module owner, Vec3d hitVec, RotationController.MotionView motion) {
        return interpolateVec(owner, hitVec, motion, owner);
    }

    public boolean interpolateVec(Module owner, Vec3d hitVec, RotationController.MotionView motion, Object ownerKey) {
        if (!isValid(owner, ownerKey) || motion == null) {
            return false;
        }
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null) {
            return false;
        }
        Vec3d eye = new Vec3d(motion.x(), motion.y(), motion.z()).add(0.0, mc.player.getEyeHeight(mc.player.getPose()), 0.0);
        Vec3d diff = hitVec.subtract(eye);
        float yaw = (float) Math.toDegrees(Math.atan2(diff.z, diff.x)) - 90.0F;
        float pitch = (float) -Math.toDegrees(Math.atan2(diff.y, Math.hypot(diff.x, diff.z)));
        float gcd = (float) (realclient.module.impl.combat.aura.util.SensitivityGcd.estimate() * 0.15);
        if (gcd > 1.0E-6F) {
            yaw = motion.yaw() + Math.round(MathHelper.wrapDegrees(yaw - motion.yaw()) / gcd) * gcd;
            pitch = motion.pitch() + Math.round((pitch - motion.pitch()) / gcd) * gcd;
        }
        pitch = MathHelper.clamp(pitch, -90.0F, 90.0F);
        motion.setYaw(yaw);
        motion.setPitch(pitch);
        this.lastYaw = yaw;
        this.lastPitch = pitch;
        return true;
    }

    /** Minimal view over a motion event (RealClient EventMotion). */
    public interface MotionView {
        double x();
        double y();
        double z();
        float yaw();
        float pitch();
        void setYaw(float yaw);
        void setPitch(float pitch);
    }

    /** True while this module's rotation request is the active one. */
    public boolean isValid(Module owner) {
        return isValid(owner, owner);
    }

    public boolean isValid(Module owner, Object ownerKey) {
        return owner != null && owner == this.currentOwner && ownerKey != null && ownerKey == this.currentOwnerKey;
    }

    /** Release ownership (source: update/refresh). */
    public void refresh(Module owner) {
        update(owner);
    }

    public void refresh(Module owner, Object ownerKey) {
        update(owner, ownerKey);
    }

    public void update(Module owner) {
        update(owner, owner);
    }

    public void update(Module owner, Object ownerKey) {
        if (owner != null && owner == this.currentOwner && ownerKey == this.currentOwnerKey) {
            this.currentOwner = null;
            this.currentOwnerKey = null;
        }
    }

    public float getLastYaw() {
        return lastYaw;
    }

    public float getLastPitch() {
        return lastPitch;
    }

    /** GCD-snapped angle from eye toward a point (Source interpolateVec). */
    public static float[] interpolateVec(Vec3d eye, Vec3d target, float gcd) {
        Vec3d diff = target.subtract(eye);
        float yaw = (float) Math.toDegrees(Math.atan2(diff.z, diff.x)) - 90.0F;
        float pitch = (float) -Math.toDegrees(Math.atan2(diff.y, Math.hypot(diff.x, diff.z)));
        if (gcd > 1.0E-6F) {
            yaw = Math.round(MathHelper.wrapDegrees(yaw) / gcd) * gcd;
            pitch = Math.round(pitch / gcd) * gcd;
        } else {
            yaw = MathHelper.wrapDegrees(yaw);
        }
        pitch = MathHelper.clamp(pitch, -90.0F, 90.0F);
        return new float[]{yaw, pitch};
    }
}
