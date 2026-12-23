package realclient.utils.render.text;

import net.minecraft.text.Style;
import net.minecraft.text.Text;
import net.minecraft.text.TextColor;
import net.minecraft.util.Formatting;

import java.util.Optional;

/** Converts a vanilla {@link Text} (styles and legacy section codes) into the Renderer2D color-code string. */
public final class TextColors {
    private TextColors() {
    }

    public static String toColored(Text text, int defaultColor) {
        if (text == null) return "";
        StringBuilder out = new StringBuilder();
        text.visit((style, segment) -> {
            int color = defaultColor;
            TextColor textColor = style.getColor();
            if (textColor != null) color = textColor.getRgb();
            appendLegacy(out, segment, color);
            return Optional.empty();
        }, Style.EMPTY);
        return out.toString();
    }

    /** Handles "§a"-style codes that servers still put inside plain strings. */
    private static void appendLegacy(StringBuilder out, String segment, int color) {
        int current = color;
        out.append(ColorFormat.color(current, 255));
        for (int i = 0; i < segment.length(); i++) {
            char c = segment.charAt(i);
            if (c == '§' && i + 1 < segment.length()) {
                Formatting formatting = Formatting.byCode(segment.charAt(i + 1));
                if (formatting != null && formatting.getColorValue() != null) {
                    current = formatting.getColorValue();
                    out.append(ColorFormat.color(current, 255));
                } else if (formatting == Formatting.RESET) {
                    current = color;
                    out.append(ColorFormat.color(current, 255));
                }
                i++;
                continue;
            }
            out.append(c);
        }
    }
}
