package realclient.utils.silentrot.automation;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.Normalizer;
import java.text.Normalizer.Form;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.OptionalLong;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class ServerAmounts {

    private static final Pattern FORMATTING = Pattern.compile("(?i)§[0-9A-FK-ORX]");

    private static final Pattern AMOUNT = Pattern.compile("(?<![\\p{L}\\p{N}])([+]?[0-9][0-9\\s\\u00a0_'’.,]*)\\s*(тыс(?:\\.|яч[аи]?)?|млн|миллион(?:а|ов)?|млрд|миллиард(?:а|ов)?|[kmbкмб])?(?!\\p{L})", 66);

    private static final Pattern SAFE_PLAYER_NAME = Pattern.compile("[A-Za-z0-9_]{1,16}");

    private static long multiplier(String var0) {
        String var1 = normalize(var0);
        if (var1.isEmpty()) {
            return 1L;
        } else if (var1.startsWith("тыс") || var1.equals("k") || var1.equals("к")) {
            return 1000L;
        } else if (var1.startsWith("млрд") || var1.startsWith("миллиард") || var1.equals("b") || var1.equals("б")) {
            return 1000000000L;
        } else {
            return !var1.startsWith("млн") && !var1.startsWith("миллион") && !var1.equals("m") && !var1.equals("м") ? 1L : 1000000L;
        }
    }

    // $VF: Removed empty exception range
    public static int positiveInt(String var0, int var1, int var2) {
        if (var0 != null && var0.matches("\\d+")) {
            try {
                return Math.max(1, Math.min(var2, Integer.parseInt(var0)));
            } catch (NumberFormatException failure) {
                return var1;
            }
        } else {
            return var1;
        }
    }

    public static boolean containsAny(String var0, String... values) {
        String var2 = normalize(var0);
        String var3 = foldCyrillicConfusables(var0);
        for (String var7 : values) {
            String var8 = normalize(var7);
            if (!var8.isEmpty() && (var2.contains(var8) || var3.contains(foldCyrillicConfusables(var8)))) {
                return true;
            }
        }
        return false;
    }

    public static String normalize(String var0) {
        if (var0 != null && !var0.isEmpty()) {
            String var1 = Normalizer.normalize(var0, Form.NFKC).replace(' ', ' ').replace('ё', 'е').replace('Ё', 'Е');
            return FORMATTING.matcher(var1).replaceAll("").toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").trim();
        } else {
            return "";
        }
    }

    public static OptionalLong largestAmount(String var0) {
        long var1 = -1L;
        for (long var4 : amounts(var0)) {
            var1 = Math.max(var1, var4);
        }
        return var1 < 0L ? OptionalLong.empty() : OptionalLong.of(var1);
    }

    public static List<Long> amounts(String var0) {
        ArrayList list = new ArrayList();
        Matcher matcher = AMOUNT.matcher(normalize(var0));
        while (matcher.find()) {
            parseAmount(matcher.group(1), matcher.group(2)).ifPresent(list::add);
        }
        return List.copyOf(list);
    }

    public static OptionalLong amountNearAnyLabel(String var0, String... values) {
        String var2 = normalize(var0);
        long var3 = -1L;
        for (String var8 : values) {
            String var9 = normalize(var8);
            int var10 = 0;
            while (!var9.isEmpty()) {
                int var11 = var2.indexOf(var9, var10);
                if (var11 < 0) {
                    break;
                }
                int var12 = Math.max(0, var11 - 48);
                int var13 = Math.min(var2.length(), var11 + var9.length() + 64);
                OptionalLong optionalLong = largestAmount(var2.substring(var12, var13));
                if (optionalLong.isPresent()) {
                    var3 = Math.max(var3, optionalLong.getAsLong());
                }
                var10 = var11 + var9.length();
            }
        }
        return var3 < 0L ? OptionalLong.empty() : OptionalLong.of(var3);
    }

    public static boolean isSafePlayerName(String var0) {
        return var0 != null && SAFE_PLAYER_NAME.matcher(var0).matches();
    }

    // $VF: Removed empty exception range
    private static OptionalLong parseAmount(String var0, String var1) {
        long var2 = multiplier(var1);
        String var4 = var0.replaceAll("[\\s\\u00a0_'’]", "");
        if (var4.isEmpty()) {
            return OptionalLong.empty();
        } else {
            try {
                int var6 = Math.max(var4.lastIndexOf(46), var4.lastIndexOf(44));
                boolean var7 = var2 > 1L && var6 >= 0 && var4.length() - var6 - 1 <= 2;
                BigDecimal bigDecimal;
                if (var7) {
                    String var8 = var4.substring(0, var6).replaceAll("\\D", "");
                    String var9 = var4.substring(var6 + 1).replaceAll("\\D", "");
                    if (var8.isEmpty() || var9.isEmpty()) {
                        return OptionalLong.empty();
                    }
                    bigDecimal = new BigDecimal(var8 + "." + var9);
                } else {
                    String var11 = var4.replaceAll("\\D", "");
                    if (var11.isEmpty()) {
                        return OptionalLong.empty();
                    }
                    bigDecimal = new BigDecimal(var11);
                }
                BigDecimal bigDecimal2 = bigDecimal.multiply(BigDecimal.valueOf(var2));
                return bigDecimal2.compareTo(BigDecimal.valueOf(Long.MAX_VALUE)) > 0 ? OptionalLong.of(Long.MAX_VALUE) : OptionalLong.of(bigDecimal2.setScale(0, RoundingMode.HALF_UP)
                    .longValueExact());
            } catch (NumberFormatException | ArithmeticException failure) {
                return OptionalLong.empty();
            }
        }
    }

    public static String foldCyrillicConfusables(String var0) {
        return normalize(var0)
            .replace('a', 'а')
            .replace('c', 'с')
            .replace('e', 'е')
            .replace('o', 'о')
            .replace('p', 'р')
            .replace('x', 'х')
            .replace('y', 'у');
    }

    private ServerAmounts() {
    }
}
