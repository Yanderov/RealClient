package realclient.module.impl.delta;

import net.minecraft.client.MinecraftClient;
import net.minecraft.text.MutableText;
import net.minecraft.text.Style;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import realclient.module.impl.visuals.ThemeModule;

import java.awt.Color;

/** Delta ChatUtil message path used by donor helper actions. */
public final class DeltaChatUtil {
    private DeltaChatUtil() {
    }

    public static void send(Object message) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null) return;
        int primary = ThemeModule.getCurrentTheme().getMain().getRGB();
        MutableText prefix = gradient("[Delta 1.21.4] » ", primary, darken(primary, 0.5F), 1, 5.0F);
        client.player.sendMessage(prefix.append(
                Text.literal(String.valueOf(message)).formatted(Formatting.GRAY)), false);
    }

    private static MutableText gradient(String value, int startColor, int endColor,
                                        int speed, float offset) {
        MutableText result = Text.literal("");
        if (value == null || value.isEmpty()) return result;
        float time = ((System.currentTimeMillis() % 10000L) / 1000.0F) * (100.0F / speed);
        int length = value.length();
        for (int index = 0; index < length; index++) {
            float gradientLength = 18.0F / offset;
            float wavePosition = (time + index / (length * gradientLength)) % 1.0F;
            float factor = (float) Math.sin(wavePosition * 3.1415938456874706D * 2.0D)
                    * 0.5F + 0.5F;
            int color = mix(startColor, endColor, factor);
            result.append(Text.literal(String.valueOf(value.charAt(index)))
                    .setStyle(Style.EMPTY.withColor(color & 0xFFFFFF)));
        }
        return result;
    }

    private static int darken(int color, float factor) {
        float[] hsb = Color.RGBtoHSB((color >> 16) & 255, (color >> 8) & 255,
                color & 255, null);
        hsb[2] = Math.max(0.0F, Math.min(1.0F, hsb[2] * factor));
        int rgb = Color.HSBtoRGB(hsb[0], hsb[1], hsb[2]);
        return (color & 0xFF000000) | (rgb & 0xFFFFFF);
    }

    private static int mix(int from, int to, float factor) {
        int alpha = (int) (((from >>> 24) & 255) + (((to >>> 24) & 255) - ((from >>> 24) & 255)) * factor);
        int red = (int) (((from >>> 16) & 255) + (((to >>> 16) & 255) - ((from >>> 16) & 255)) * factor);
        int green = (int) (((from >>> 8) & 255) + (((to >>> 8) & 255) - ((from >>> 8) & 255)) * factor);
        int blue = (int) ((from & 255) + ((to & 255) - (from & 255)) * factor);
        return alpha << 24 | red << 16 | green << 8 | blue;
    }
}
