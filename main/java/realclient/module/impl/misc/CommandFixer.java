package realclient.module.impl.misc;

import java.util.Locale;
import java.util.Map;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;

/** Dimasik CommandFixer: fixes keyboard layout and case of server commands typed in chat. */
@IModule(name = "CommandFixer", description = "Fixes keyboard layout and case of server commands", category = Category.MISC, bind = -1)
@Environment(EnvType.CLIENT)
public class CommandFixer extends Module {
    private static CommandFixer instance;

    private static final Map<String, String> MAP = Map.ofEntries(
        Map.entry(".ыэфцт", "/spawn"),
        Map.entry(".ызфцт", "/spawn"),
        Map.entry(".фр", "/ah"),
        Map.entry(".кез", "/rtp"),
        Map.entry(".из", "/bp"),
        Map.entry(".умутеырщз", "/eventshop"),
        Map.entry(".туфк", "/near"),
        Map.entry(".рщьу", "/home"),
        Map.entry(".ырщз", "/shop")
    );

    public CommandFixer() {
        instance = this;
    }

    public static CommandFixer getInstance() {
        return instance;
    }

    public static boolean active() {
        return instance != null && instance.enable;
    }

    public static String resolveText(String text) {
        if (text != null && !text.isEmpty()) {
            int count = 0;

            while (count < text.length() && !Character.isWhitespace(text.charAt(count))) {
                count++;
            }

            String otherText = text.substring(0, count).toLowerCase(Locale.ROOT);
            String nextText = otherText.startsWith("/") ? "." + otherText.substring(1) : otherText;
            String prevText = MAP.get(nextText);
            if (prevText == null && text.startsWith("/")) {
                prevText = otherText;
            }

            return prevText == null ? text : prevText + text.substring(count);
        } else {
            return text;
        }
    }
}
