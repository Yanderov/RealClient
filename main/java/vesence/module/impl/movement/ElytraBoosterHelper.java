package vesence.module.impl.movement;

import net.minecraft.client.MinecraftClient;

/**
 * ElytraBoosterHelper ported from Toshiba: mouse-sensitivity GCD quantization helpers
 * used to snap candidate rotations to reachable sensitivity steps.
 */
public final class ElytraBoosterHelper {
    private ElytraBoosterHelper() {
        throw new UnsupportedOperationException("This is a utility class and cannot be instantiated");
    }

    public static float resolveFloatCompat(float f) {
        float step = getFloatAlt();
        return Math.round(f / step) * step;
    }

    public static float getFloatAlt() {
        return (float) (getFloatImpl() * 0.15);
    }

    public static float getFloatImpl() {
        double sensitivity = MinecraftClient.getInstance().options.getMouseSensitivity().getValue();
        double d = sensitivity / 0.15F / 8.0;
        double d2 = Math.cbrt(d);
        float f = (float) ((d2 - 0.2F) / 0.6F * 0.6 + 0.2);
        return f * f * f * 8.0F;
    }

    public static float resolveFloatNext(float f) {
        return Math.round(f / getFloatAlt());
    }
}
