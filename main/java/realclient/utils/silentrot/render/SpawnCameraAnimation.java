package realclient.utils.silentrot.render;

import net.minecraft.util.math.Vec3d;

/** Быстрый плавный переход камеры при телепортации (Silent SpawnCameraAnimation, 260 мс, кубическое затухание). */
public final class SpawnCameraAnimation {

    private long startedAt;

    private Vec3d origin;

    public static final long DURATION_NANOS = 260000000L;

    public void start(Vec3d origin, long startedAt) {
        this.origin = origin;
        this.startedAt = startedAt;
    }

    public Vec3d sample(Vec3d vector, long now) {
        if (this.origin == null) {
            return null;
        } else {
            double progress = Math.clamp((now - this.startedAt) / 2.6E8, 0.0, 1.0);
            if (progress >= 1.0) {
                this.reset();
                return null;
            } else {
                double rest = 1.0 - progress;
                return this.origin.lerp(vector, 1.0 - rest * rest * rest);
            }
        }
    }

    public void reset() {
        this.origin = null;
    }
}
