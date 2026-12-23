package realclient.utils.render.text;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;

@Environment(EnvType.CLIENT)
public final class ColorFormat {

    private static final int STRIP_CACHE_MAX = 1024;
    private static final Map<String, String> STRIP_CACHE = new LinkedHashMap<>(256, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, String> eldest) {
            return size() > STRIP_CACHE_MAX;
        }
    };

    public static final Pattern PATTERN = Pattern.compile(
            "\\$\\{(rgba|rgb)\\((\\d{1,3}),(\\d{1,3}),(\\d{1,3})(?:,(\\d{1,3}))?\\)}|\\$\\{reset}",
            Pattern.CASE_INSENSITIVE
    );

    private ColorFormat() {}

    public static String color(int red, int green, int blue) {
        return "${rgb(" + red + ',' + green + ',' + blue + ")}";
    }

    public static String color(int red, int green, int blue, int alpha) {
        return "${rgba(" + red + ',' + green + ',' + blue + ',' + alpha + ")}";
    }

    public static String color(int packed) {
        return color(
                (packed >>> 16) & 0xFF,
                (packed >>> 8) & 0xFF,
                packed & 0xFF,
                (packed >>> 24) & 0xFF);
    }

    public static String color(int packed, int alpha) {
        return color(
                (packed >>> 16) & 0xFF,
                (packed >>> 8) & 0xFF,
                packed & 0xFF,
                alpha);
    }

    public static String reset() {
        return "${reset}";
    }

    public static String strip(String text) {
        if (text.indexOf("${") < 0) return text;
        synchronized (STRIP_CACHE) {
            String cached = STRIP_CACHE.get(text);
            if (cached != null) return cached;
            String stripped = FontFormat.strip(PATTERN.matcher(text).replaceAll(""));
            STRIP_CACHE.put(text, stripped);
            return stripped;
        }
    }
}
