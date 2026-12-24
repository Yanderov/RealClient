package realclient.zenith;

import net.minecraft.client.MinecraftClient;
import realclient.module.api.Module;
import realclient.module.impl.combat.aura.Angle;
import realclient.module.impl.combat.aura.AngleConfig;
import realclient.module.impl.combat.aura.AngleConnection;
import realclient.module.impl.combat.aura.impl.LinearConstructor;
import realclient.module.impl.combat.aura.util.TaskPriority;

/**
 * Silent rotations for the modules ported from Zenith: replaces Zenith's RotationManager.request(...)
 * with the client's own rotation pipeline (AngleConnection), so the Aura and these modules share one owner.
 */
public final class ZRotation {
    /** Instant (snap) rotation without move correction: Zenith's FunTimeRotationProvider. */
    private static final AngleConfig SNAP = new AngleConfig(LinearConstructor.INSTANCE, false, false);
    private static final AngleConfig SNAP_MOVE_FIX = new AngleConfig(LinearConstructor.INSTANCE, true, false);

    private ZRotation() {
    }

    /** The rotation the server currently sees (or the camera when nothing is overriding it). */
    public static RotationAngle current() {
        Angle angle = AngleConnection.INSTANCE.getRotation();
        return new RotationAngle(angle.getYaw(), angle.getPitch());
    }

    /** The rotation override currently applied by the rotation pipeline, or null when the camera rules. */
    public static RotationAngle currentOrNull() {
        Angle angle = AngleConnection.INSTANCE.getCurrentAngle();
        return angle == null ? null : new RotationAngle(angle.getYaw(), angle.getPitch());
    }

    /** The last rotation the server received from us. */
    public static RotationAngle lastServer() {
        Angle angle = AngleConnection.INSTANCE.getServerAngle();
        return new RotationAngle(angle.getYaw(), angle.getPitch());
    }

    public static void request(RotationAngle angle, int priority, Module provider) {
        request(angle, priority, 1, false, provider);
    }

    public static void request(RotationAngle angle, int priority, int ticks, Module provider) {
        request(angle, priority, ticks, false, provider);
    }

    public static void request(RotationAngle angle, int priority, int ticks, boolean moveFix, Module provider) {
        if (angle == null || angle.isInvalid() || MinecraftClient.getInstance().player == null) {
            return;
        }
        AngleConnection.INSTANCE.rotateTo(new Angle(angle.getYaw(), angle.getPitch()), Math.max(1, ticks),
                moveFix ? SNAP_MOVE_FIX : SNAP, toTaskPriority(priority), provider);
    }

    private static TaskPriority toTaskPriority(int priority) {
        if (priority >= 70) {
            return TaskPriority.WALL_BYPASS;
        }
        if (priority >= 4) {
            return TaskPriority.MODULE_OVERRIDE;
        }
        return priority >= 3 ? TaskPriority.HIGH_IMPORTANCE_1 : TaskPriority.NORMAL;
    }
}
