package realclient.utils.render.text;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import ru.fruzz.xtzprotect.sdk.annotations.ForceFlass;

import java.util.regex.Pattern;

@Environment(EnvType.CLIENT)
@ForceFlass
public final class FontFormat {
    public static final Pattern PATTERN = Pattern.compile("\\$\\{font\\(([A-Za-z0-9_.-]+)\\)}");

    private FontFormat() {
    }

    public static String font(FontObject font) {
        if (font == null) return "";
        return "${font(" + font.id + ")}";
    }

    public static boolean contains(String text) {
        return text != null && text.indexOf("${font(") >= 0 && PATTERN.matcher(text).find();
    }

    public static String strip(String text) {
        if (text == null || text.indexOf("${font(") < 0) return text;
        return PATTERN.matcher(text).replaceAll("");
    }
}
