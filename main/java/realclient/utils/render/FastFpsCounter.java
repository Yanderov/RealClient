package realclient.utils.render;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

@Environment(EnvType.CLIENT)
public final class FastFpsCounter {
    private static final long SAMPLE_NANOS = 100_000_000L;

    private static long sampleStartNanos;
    private static int frames;
    private static int fps;

    private FastFpsCounter() {
    }

    public static void onHudFrame() {
        long now = System.nanoTime();
        if (sampleStartNanos == 0L) {
            sampleStartNanos = now;
            frames = 1;
            return;
        }

        frames++;
        long elapsed = now - sampleStartNanos;
        if (elapsed < SAMPLE_NANOS) return;

        fps = (int) Math.max(0L, Math.round(frames * 1_000_000_000D / elapsed));
        frames = 0;
        sampleStartNanos = now;
    }

    public static int get(int vanillaFps) {
        return fps > 0 ? fps : Math.max(0, vanillaFps);
    }
}
