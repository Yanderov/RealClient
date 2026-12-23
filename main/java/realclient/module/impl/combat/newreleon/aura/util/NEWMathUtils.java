package realclient.module.impl.combat.newreleon.aura.util;

import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.client.MinecraftClient;

public final class NEWMathUtils {
    private NEWMathUtils() {
    }

    public static float getRandom(float min, float max) {
        if (min == max) {
            return min;
        }
        if (max < min) {
            float tmp = min;
            min = max;
            max = tmp;
        }
        return (float) ThreadLocalRandom.current().nextDouble(min, max);
    }

    public static double computeGcd() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null || client.options == null) {
            return 0.0;
        }
        double sensitivity = client.options.getMouseSensitivity().getValue();
        double factor = sensitivity * 0.6D + 0.2D;
        return factor * factor * factor * 1.2D;
    }
}
