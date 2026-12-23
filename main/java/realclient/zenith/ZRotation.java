package realclient.zenith;

import net.minecraft.client.MinecraftClient;
import realclient.module.api.Module;
import realclient.module.impl.combat.newreleon.aura.NEWAngle;
import realclient.module.impl.combat.newreleon.aura.NEWAngleConfig;
import realclient.module.impl.combat.newreleon.aura.NEWAngleConnection;
import realclient.module.impl.combat.newreleon.aura.impl.NEWLinearConstructor;
import realclient.module.impl.combat.newreleon.aura.util.NEWTaskPriority;

/**
 * Silent rotations for the modules ported from Zenith: replaces Zenith's RotationManager.request(...)
 * with the client's own rotation pipeline (NEWAngleConnection), so the Aura and these modules share one owner.
 */
public final class ZRotation {
    /** Instant (snap) rotation without move correction: Zenith's FunTimeRotationProvider. */
    private static final NEWAngleConfig SNAP = new NEWAngleConfig(NEWLinearConstructor.INSTANCE, false, false);
    private static final NEWAngleConfig SNAP_MOVE_FIX = new NEWAngleConfig(NEWLinearConstructor.INSTANCE, true, false);

    private ZRotation() {
    }

    /** The rotation the server currently sees (or the camera when nothing is overriding it). */
    public static RotationAngle current() {
        NEWAngle angle = NEWAngleConnection.INSTANCE.getRotation();
        return new RotationAngle(angle.getYaw(), angle.getPitch());
    }

    /** The rotation override currently applied by the rotation pipeline, or null when the camera rules. */
    public static RotationAngle currentOrNull() {
        NEWAngle angle = NEWAngleConnection.INSTANCE.getCurrentAngle();
        return angle == null ? null : new RotationAngle(angle.getYaw(), angle.getPitch());
    }

    /** The last rotation the server received from us. */
    public static RotationAngle lastServer() {
        NEWAngle angle = NEWAngleConnection.INSTANCE.getServerAngle();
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
        NEWAngleConnection.INSTANCE.rotateTo(new NEWAngle(angle.getYaw(), angle.getPitch()), Math.max(1, ticks),
                moveFix ? SNAP_MOVE_FIX : SNAP, toTaskPriority(priority), provider);
    }

    private static NEWTaskPriority toTaskPriority(int priority) {
        if (priority >= 70) {
            return NEWTaskPriority.WALL_BYPASS;
        }
        if (priority >= 4) {
            return NEWTaskPriority.MODULE_OVERRIDE;
        }
        return priority >= 3 ? NEWTaskPriority.HIGH_IMPORTANCE_1 : NEWTaskPriority.NORMAL;
    }
}
