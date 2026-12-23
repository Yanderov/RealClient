package realclient.utils.chat;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.text.ClickEvent;
import net.minecraft.text.HoverEvent;
import net.minecraft.text.MutableText;
import net.minecraft.text.Style;
import net.minecraft.text.StyleSpriteSource;
import net.minecraft.text.Text;
import net.minecraft.text.TextColor;
import net.minecraft.util.Identifier;
import realclient.utils.render.ColorUtil;

import java.io.File;

@Environment(EnvType.CLIENT)
public final class ClientChat {
    public static final String STYLE_MARKER = "realclient:client_chat";

    private static final int INFO_COLOR = 0xA9AFBA;
    private static final int SECONDARY_COLOR = 0x737A86;
    private static final int ERROR_COLOR = 0xFF607A;
    private static final int WARNING_COLOR = 0xFFC866;

    private static final Identifier LOGO_FONT = Identifier.of("realclient", "chat_logo");
    private static final Identifier ICON_FONT = Identifier.of("realclient", "chat_icon");
    private static final Identifier ICON_NEW_FONT = Identifier.of("realclient", "chat_icon_new");
    private static final Identifier ESSENCE_FONT = Identifier.of("realclient", "chat_essence");

    public enum Kind {
        INFO,
        SUCCESS,
        WARNING,
        ERROR
    }

    public enum ActionTone {
        PRIMARY,
        NEUTRAL,
        DANGER
    }

    public enum Icon {
        LOGO(LOGO_FONT, "A"),
        CONFIG(ICON_FONT, "D"),
        FRIENDS(ICON_FONT, "y"),
        STAFF(ICON_FONT, "E"),
        BIND(ICON_FONT, "c"),
        MACRO(ICON_FONT, "B"),
        WAYPOINT(ICON_NEW_FONT, "n"),
        EVENT(ESSENCE_FONT, "r"),
        DEBUG(ESSENCE_FONT, "h"),
        PARTY(ICON_FONT, "y"),
        ITEM(ICON_FONT, "F");

        private final Identifier font;
        private final String glyph;

        Icon(Identifier font, String glyph) {
            this.font = font;
            this.glyph = glyph;
        }
    }

    private ClientChat() {
    }

    public static void info(String source, String message) {
        send(source, Kind.INFO, legacy(message));
    }

    public static void info(String source, Text message) {
        send(source, Kind.INFO, message);
    }

    public static void success(String source, String message) {
        send(source, Kind.SUCCESS, legacy(message));
    }

    public static void success(String source, Text message) {
        send(source, Kind.SUCCESS, message);
    }

    public static void warning(String source, String message) {
        send(source, Kind.WARNING, colored(stripLegacy(message), WARNING_COLOR));
    }

    public static void error(String source, String message) {
        send(source, Kind.ERROR, danger(stripLegacy(message)));
    }

    public static void error(String source, Text message) {
        send(source, Kind.ERROR, message);
    }

    public static void important(String source, String message) {
        send(source, Kind.INFO, theme(message));
    }

    public static void entry(String source, Icon icon, Text content) {
        MutableText body = Text.empty()
                .append(icon(icon, SECONDARY_COLOR))
                .append(secondary("  "))
                .append(content.copy());
        send(source, Kind.INFO, body);
    }

    public static void detail(Icon icon, Text content) {
        MutableText line = markedLine()
                .append(secondary("  "))
                .append(colored("│", themeColor()))
                .append(secondary("  "));
        if (icon != null) {
            line.append(icon(icon, SECONDARY_COLOR)).append(secondary("  "));
        }
        line.append(content == null ? Text.empty() : content.copy());
        dispatch(line);
    }

    public static void send(String source, Kind kind, Text message) {
        MutableText line = markedLine();
        line.append(theme(normalizeSource(source)));
        line.append(kind == Kind.ERROR ? danger(" -> ") : secondary(" -> "));
        line.append(message == null ? Text.empty() : message.copy());
        dispatch(line);
    }

    public static MutableText muted(String text) {
        return colored(text, INFO_COLOR);
    }

    public static MutableText secondary(String text) {
        return colored(text, SECONDARY_COLOR);
    }

    public static MutableText danger(String text) {
        return colored(text, ERROR_COLOR);
    }

    public static MutableText theme(String text) {
        return colored(text, themeColor());
    }

    public static MutableText labelValue(String label, Object value) {
        return Text.empty()
                .append(muted(label))
                .append(theme(String.valueOf(value)));
    }

    public static MutableText state(String text, boolean active) {
        return Text.empty()
                .append(secondary("["))
                .append(active ? theme(text) : secondary(text))
                .append(secondary("]"));
    }

    public static MutableText suggestAction(String label, String command, ActionTone tone, String tooltip) {
        int color = actionColor(tone);
        MutableText action = Text.literal(label == null ? "" : label)
                .setStyle(Style.EMPTY
                        .withColor(TextColor.fromRgb(color))
                        .withClickEvent(new ClickEvent.SuggestCommand(command == null ? "" : command))
                        .withHoverEvent(new HoverEvent.ShowText(actionHint(tooltip, command))));
        return Text.empty().append(secondary("["))
                .append(action)
                .append(secondary("]"));
    }

    public static MutableText copyAction(String label, String value, ActionTone tone, String tooltip) {
        int color = actionColor(tone);
        MutableText action = Text.literal(label == null ? "" : label)
                .setStyle(Style.EMPTY
                        .withColor(TextColor.fromRgb(color))
                        .withClickEvent(new ClickEvent.CopyToClipboard(value == null ? "" : value))
                        .withHoverEvent(new HoverEvent.ShowText(Text.literal(
                                tooltip == null || tooltip.isBlank() ? "Click to copy" : tooltip))));
        return Text.empty().append(secondary("["))
                .append(action)
                .append(secondary("]"));
    }

    public static MutableText openFileAction(String label, File file, ActionTone tone, String tooltip) {
        int color = actionColor(tone);
        MutableText action = Text.literal(label == null ? "" : label)
                .setStyle(Style.EMPTY
                        .withColor(TextColor.fromRgb(color))
                        .withClickEvent(new ClickEvent.OpenFile(file))
                        .withHoverEvent(new HoverEvent.ShowText(Text.literal(
                                tooltip == null || tooltip.isBlank() ? "Click to open" : tooltip))));
        return Text.empty().append(secondary("["))
                .append(action)
                .append(secondary("]"));
    }

    public static MutableText actionGap() {
        return secondary("  ");
    }

    public static MutableText icon(Icon icon, int rgb) {
        if (icon == null) return Text.empty();
        return Text.literal(icon.glyph).setStyle(Style.EMPTY
                .withFont(new StyleSpriteSource.Font(icon.font))
                .withColor(TextColor.fromRgb(rgb & 0xFFFFFF)));
    }

    public static boolean isClientMessage(Text message) {
        return message != null && STYLE_MARKER.equals(message.getStyle().getInsertion());
    }

    public static MutableText legacy(String value) {
        value = realclient.utils.lang.Lang.tr(value);
        MutableText result = Text.empty();
        if (value == null || value.isEmpty()) return result;

        StringBuilder buffer = new StringBuilder();
        LegacyTone tone = LegacyTone.MUTED;
        for (int i = 0; i < value.length(); i++) {
            char current = value.charAt(i);
            if (current == '\u00a7' && i + 1 < value.length()) {
                appendTone(result, buffer, tone);
                tone = toneFor(value.charAt(++i));
            } else {
                buffer.append(current);
            }
        }
        appendTone(result, buffer, tone);
        return result;
    }

    private static String normalizeSource(String source) {
        return source == null || source.isBlank() ? "RealClient" : source.trim();
    }

    private static int themeColor() {
        return ColorUtil.theme(255) & 0xFFFFFF;
    }

    private static MutableText markedLine() {
        return Text.empty().setStyle(Style.EMPTY.withInsertion(STYLE_MARKER));
    }

    private static MutableText colored(String text, int rgb) {
        return Text.literal(text == null ? "" : realclient.utils.lang.Lang.tr(text))
                .setStyle(Style.EMPTY.withColor(TextColor.fromRgb(rgb & 0xFFFFFF)));
    }

    private static String stripLegacy(String value) {
        return value == null ? "" : value.replaceAll("§.", "");
    }

    private static int actionColor(ActionTone tone) {
        return switch (tone == null ? ActionTone.NEUTRAL : tone) {
            case PRIMARY -> themeColor();
            case NEUTRAL -> INFO_COLOR;
            case DANGER -> ERROR_COLOR;
        };
    }

    private static Text actionHint(String tooltip, String command) {
        MutableText hint = Text.empty();
        if (tooltip != null && !tooltip.isBlank()) {
            hint.append(muted(tooltip));
        }
        if (command != null && !command.isBlank()) {
            if (!hint.getString().isEmpty()) hint.append(secondary("\n"));
            hint.append(theme(command));
        }
        return hint;
    }

    private static void dispatch(Text text) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null) return;
        client.execute(() -> {
            if (client.player != null) {
                client.player.sendMessage(text, false);
            } else if (client.inGameHud != null) {
                client.inGameHud.getChatHud().addMessage(text);
            }
        });
    }

    private enum LegacyTone {
        MUTED,
        THEME,
        ERROR,
        SECONDARY
    }

    private static LegacyTone toneFor(char code) {
        return switch (Character.toLowerCase(code)) {
            case 'a', 'b', 'e', 'f' -> LegacyTone.THEME;
            case 'c', '4' -> LegacyTone.ERROR;
            case '8' -> LegacyTone.SECONDARY;
            default -> LegacyTone.MUTED;
        };
    }

    private static void appendTone(MutableText result, StringBuilder buffer, LegacyTone tone) {
        if (buffer.isEmpty()) return;
        String text = buffer.toString();
        buffer.setLength(0);
        result.append(switch (tone) {
            case THEME -> theme(text);
            case ERROR -> danger(text);
            case SECONDARY -> secondary(text);
            case MUTED -> muted(text);
        });
    }
}
