package realclient.module.impl.combat.aura.util;

import net.minecraft.client.MinecraftClient;

/** Dimasik SensitivityMustBeState port: mouse GCD snapping used by SmoothRotationMode. */
public final class SensitivityGcd {
    private static final double Ol3 = 0.2F;

    private SensitivityGcd() {
    }

    public static double estimate() {
        MinecraftClient mc = MinecraftClient.getInstance();
        boolean flag = mc.player != null && !mc.options.smoothCameraEnabled
                && mc.options.getPerspective().isFirstPerson() && mc.player.isUsingSpyglass();
        return resolve(mc.options.getMouseSensitivity().getValue(), flag);
    }

    public static double resolve(double value, boolean flag) {
        if (Double.isFinite(value) && !(value < 0.0) && !(value > 1.0)) {
            double delta = value * 0.6F + Ol3;
            return delta * delta * delta * (flag ? 1.0 : 8.0);
        } else {
            throw new IllegalArgumentException("Sensitivity must be within 0..1");
        }
    }

    public static float calculate(float value) {
        return clamp(value, estimate());
    }

    public static float clamp(float value, double delta) {
        if (Float.isFinite(value) && Double.isFinite(delta) && !(delta <= 0.0)) {
            double alpha = delta * 0.15F;
            return computeTime(Math.round(value / alpha), delta);
        } else {
            throw new IllegalArgumentException("Invalid mouse delta or gain");
        }
    }

    public static float computeTime(long time, double value) {
        return (float) (time * value) * 0.15F;
    }
}
