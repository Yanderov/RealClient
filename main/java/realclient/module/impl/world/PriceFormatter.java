package realclient.module.impl.world;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraft.scoreboard.ScoreboardEntry;
import net.minecraft.scoreboard.ScoreboardObjective;
import net.minecraft.scoreboard.Team;
import net.minecraft.text.ClickEvent;
import net.minecraft.text.Text;

public final class PriceFormatter {
    public static final int COUNT = 49;
    private static final Pattern IUGRIF_SS = Pattern.compile("(?iu)гриф\\s*#\\s*(\\d{1,5})");
    private static final Pattern HTTPS_CAPTCHA_REALLYWORLD = Pattern.compile("https://captcha\\.reallyworld\\.me/authorize/[a-fA-F0-9-]{36}");
    private static final Pattern PATTERN = Pattern.compile("(?imu)^\\h*добро\\h+пожаловать\\h+на\\h+сервер\\h+reallyworld!\\h*(?:$|\\R)");
    private static final Pattern PATTERN_VALUE = Pattern.compile("(?imu)^\\s*баланс\\s*»\\s*ваш баланс\\s*:\\s*([0-9][0-9\\s,.\\u202f]*)₪\\s*$");

    public static boolean matchesText(String text) {
        return resolveText(text).toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").contains("неверный регистр ника");
    }

    public static boolean acceptsText(String text) {
        return Pattern.compile("(?<![a-z0-9/])/login\\s+пароль(?![а-яёa-z0-9])")
            .matcher(resolveText(text).toLowerCase(Locale.ROOT)).find();
    }

    public static Optional<URI> createUri(String text) {
        try {
            URI uri = URI.create(text);
            if ("https".equalsIgnoreCase(uri.getScheme()) && "captcha.reallyworld.me".equalsIgnoreCase(uri.getHost())
                && uri.getUserInfo() == null && uri.getPort() == -1 && uri.getQuery() == null && uri.getFragment() == null
                && uri.getPath().matches("/authorize/[a-fA-F0-9-]{36}")) {
                UUID.fromString(uri.getPath().substring("/authorize/".length()));
                return Optional.of(uri);
            }
        } catch (RuntimeException ignored) {
        }
        return Optional.empty();
    }

    public static int parseScoreboard(Scoreboard scoreboard) {
        if (scoreboard == null) return -1;
        for (ScoreboardObjective objective : scoreboard.getObjectives()) {
            int count = parseText(objective.getDisplayName().getString());
            if (count > 0) return count;
            for (ScoreboardEntry entry : scoreboard.getScoreboardEntries(objective)) {
                count = parseText(entry.owner());
                if (count > 0) return count;
                if (entry.display() != null) {
                    count = parseText(entry.display().getString());
                    if (count > 0) return count;
                }
            }
        }
        for (Team team : scoreboard.getTeams()) {
            int index = parseText(team.getPrefix().getString() + team.getSuffix().getString());
            if (index > 0) return index;
        }
        return -1;
    }

    public static String resolveText(String text) {
        return text == null ? "" : text.replaceAll("§[0-9a-fk-orxA-FK-ORX]", "").replace('\u00a0', ' ');
    }

    public static long computeTime(long time, long otherTime) {
        return time > 0L && otherTime >= 0L && time > otherTime ? time - otherTime : 0L;
    }

    public static boolean isTextListValid(List<String> textList) {
        for (String text : textList) {
            String other = resolveText(text).toLowerCase(Locale.ROOT);
            if (other.contains("цен") || other.contains("стоим") || other.contains("ромаш") || other.contains("price")) {
                Matcher m = Pattern.compile("\\d(?:[\\d\\s,_\\.]*\\d)?").matcher(other);
                if (m.find() && m.group().replaceAll("[^0-9]", "").equals("149")) return true;
            }
        }
        return false;
    }

    public static boolean isTextValid(String text, String otherText) {
        return otherText != null && otherText.matches("[A-Za-z0-9_]{1,16}")
            && Pattern.compile("(?iu)запрос\\s+отправлен\\s+игроку\\s+" + Pattern.quote(otherText) + "(?![a-z0-9_])")
                .matcher(resolveText(text)).find();
    }

    public static int parseText(String text) {
        Matcher m = IUGRIF_SS.matcher(resolveText(text));
        if (!m.find()) return -1;
        int count = Integer.parseInt(m.group(1));
        return count > 0 ? count : -1;
    }

    public static boolean checkText(String text, int count) {
        if (count >= 1 && count <= 96) {
            int index = (count - 1) / 32 + 1;
            return resolveText(text).toLowerCase(Locale.ROOT).replace('ё', 'е').contains("выбор мира грифа " + index + "/3");
        }
        return false;
    }

    public static int calculate(int count) {
        return count == 79 ? 46 : 49;
    }

    public static int parseCount(String text) {
        String other = resolveText(text).toLowerCase(Locale.ROOT);
        if (other.contains("команд") && other.contains("повторн")) {
            Matcher m = Pattern.compile("(?iu)подождите\\s+(\\d{1,4})\\s*сек").matcher(other);
            return m.find() ? Integer.parseInt(m.group(1)) : -1;
        }
        return -1;
    }

    public static Optional<URI> findUri(String text) {
        Matcher m = HTTPS_CAPTCHA_REALLYWORLD.matcher(resolveText(text));
        return m.find() ? createUri(m.group()) : Optional.empty();
    }

    public static boolean isValidText(String text) {
        return PATTERN.matcher(resolveText(text).replace("\\n", "\n")).find();
    }

    public static boolean isCountValid(int count, int index) {
        return index == 79 ? count >= 79 : count > index;
    }

    private PriceFormatter() {
    }

    public static Optional<URI> computeUri(Text text) {
        if (text == null) return Optional.empty();
        if (text.getStyle().getClickEvent() instanceof ClickEvent.OpenUrl openUrl) {
            try {
                Optional<URI> found = createUri(openUrl.uri().toString());
                if (found.isPresent()) return found;
            } catch (Throwable ignored) {
            }
        }
        for (Text sibling : text.getSiblings()) {
            Optional<URI> found = computeUri(sibling);
            if (found.isPresent()) return found;
        }
        return findUri(text.getString());
    }

    public static long findTime(String text) {
        Matcher m = PATTERN_VALUE.matcher(resolveText(text));
        if (!m.find()) return -1L;
        String other = m.group(1).replaceAll("[\\s\\u202f]", "");
        if (other.matches("[0-9]{1,3}(?:[,.][0-9]{3})+")) other = other.replace(",", "").replace(".", "");
        else if (other.matches("(?:[0-9]+|[0-9]{1,3}(?:,[0-9]{3})+)(?:\\.[0-9]{1,2})?")) other = other.replace(",", "");
        else if (other.matches("[0-9]+,[0-9]{1,2}")) other = other.replace(',', '.');
        else return -1L;
        try {
            return new BigDecimal(other).setScale(0, RoundingMode.DOWN).longValueExact();
        } catch (ArithmeticException | NumberFormatException ex) {
            return -1L;
        }
    }

    public static boolean isTextValid(String text) {
        String other = resolveText(text).toLowerCase(Locale.ROOT);
        return other.contains("неверный пароль") || other.contains("неправильный пароль") || other.contains("пароль невер")
            || other.contains("пароль не подош") || other.contains("incorrect password") || other.contains("wrong password");
    }
}
