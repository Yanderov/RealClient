package realclient.module.impl.movement;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.util.math.Vec3d;

@Environment(EnvType.CLIENT)
public class FreecamState {
    public static Vec3d pos = null;
    public static Vec3d prevPos = null;
    public static float yaw;
    public static float pitch;
    public static float prevYaw;
    public static float prevPitch;

    /** Exit animation (dimasik FreeCam): the camera glides back to the player over 380 ms. */
    public static boolean exiting = false;
    public static Vec3d exitStartPos = null;
    public static float exitStartYaw;
    public static float exitStartPitch;
    public static long exitStartNanos;
    public static final long EXIT_NANOS = 380_000_000L;

    public static float exitProgress() {
        float t = (float) (System.nanoTime() - exitStartNanos) / (float) EXIT_NANOS;
        return Math.max(0.0F, Math.min(1.0F, t));
    }

    public static float easeOutCubic(float t) {
        float inv = 1.0F - t;
        return 1.0F - inv * inv * inv;
    }
}
