package realclient.utils.chat;

/**
 * Word Bypass library: defuses profanity for chat filters by appending "1" after every
 * profane word, preserving the rest of the message untouched.
 *
 * <p>Detection is normalization-based, not a plain substring search:
 * <ul>
 *   <li>case-insensitive, ё/е unified;</li>
 *   <li>leet-speak decoded (0,1,3,4,7,@,$,!) before matching;</li>
 *   <li>confusable homoglyphs folded both ways (Cyrillic lookalikes to Latin for English
 *       roots, Latin lookalikes to Cyrillic for Russian roots), so mixed-script
 *       obfuscation like "fуck" or "x&#1091;й" is still caught;</li>
 *   <li>separators inside a word are stripped ("f.u.c.k", "ху_й", "f-u-c-k");</li>
 *   <li>runs of spaced single letters are joined ("f u c k");</li>
 *   <li>repeated letters are collapsed for matching ("хуууй", "fuuuck").</li>
 * </ul>
 *
 * <p>Russian roots match anywhere in a word (inflections share prefixes). English roots
 * match at the start of a word with a short tail (plurals/-ing/-er), which keeps common
 * clean words like "class", "assembly" or "titanic" from false-positiving on short roots
 * such as "ass" or "tit". Insertion is idempotent: an already-bypassed word ending in
 * "1" is left alone.
 */
public final class WordBypass {
    private WordBypass() {
    }

    /** Russian profanity roots (normalized: lowercase, ё merged into е). */
    private static final String[] RU_ROOTS = {
            "хуй", "хуя", "хуе", "хуев", "хуйня", "хуесос", "нахуй", "похуй",
            "пизд", "пизда", "пиздец", "бляд", "блядина", "блядство",
            "ебал", "ебало", "ебан", "еблан", "ебли", "ебл", "ебу", "ебы", "ебать", "ебну", "еба",
            "заеб", "охуе", "ахуе", "охуел", "ахуел",
            "сука", "суки", "сукин", "пидор", "пидар", "пидорас", "пидарас", "педик", "педрик", "гомик",
            "гандон", "кондон", "мудак", "долбаеб", "долбо", "долб",
            "залуп", "шлюх", "трах", "дроч", "письк", "писк", "сиськ", "жоп", "говн", "дерьм", "манд"
    };

    /** English profanity roots (normalized lowercase Latin). Short roots are length-guarded. */
    private static final String[] EN_ROOTS = {
            "fuck", "motherfucker", "shit", "bullshit", "bitch", "bastard",
            "cock", "dick", "pussy", "whore", "slut", "asshole", "cum", "tit", "fag", "ass"
    };

    private static final int EN_SHORT_ROOT_MAX = 3;

    /** Returns the message with "1" appended after every profane word. Null stays null. */
    public static String bypass(String message) {
        if (message == null || message.isEmpty()) {
            return message;
        }
        StringBuilder out = new StringBuilder(message.length() + 16);
        int i = 0;
        int n = message.length();
        String accLatin = null;
        String accCyrillic = null;
        boolean prevBufferedSingle = false;
        while (i < n) {
            char c = message.charAt(i);
            if (Character.isWhitespace(c)) {
                out.append(c);
                if (c != ' ' || !prevBufferedSingle) {
                    accLatin = null;
                    accCyrillic = null;
                    prevBufferedSingle = false;
                }
                i++;
                continue;
            }
            int start = i;
            while (i < n && !Character.isWhitespace(message.charAt(i))) {
                i++;
            }
            String token = message.substring(start, i);
            String latinRaw = lettersOnly(token, true);
            String cyrillicRaw = lettersOnly(token, false);
            String latin = collapseRepeats(latinRaw);
            String cyrillic = collapseRepeats(cyrillicRaw);
            boolean singleLetter = latin.length() == 1 || cyrillic.length() == 1;

            if (singleLetter && accLatin != null) {
                String combinedLatinRaw = accLatin + latinRaw;
                String combinedCyrillicRaw = accCyrillic + cyrillicRaw;
                String combinedLatin = collapseRepeats(combinedLatinRaw);
                String combinedCyrillic = collapseRepeats(combinedCyrillicRaw);
                if (isProfane(combinedLatinRaw, combinedCyrillicRaw) || isProfane(combinedLatin, combinedCyrillic)) {
                    appendTokenWithBypass(out, token, !endsWithBypassDigit(token));
                    accLatin = null;
                    accCyrillic = null;
                    prevBufferedSingle = false;
                } else {
                    // The run may still become profane with the next letter ("f u c k").
                    accLatin = combinedLatinRaw;
                    accCyrillic = combinedCyrillicRaw;
                    out.append(token);
                    prevBufferedSingle = true;
                }
                continue;
            }
            if (singleLetter) {
                accLatin = latinRaw;
                accCyrillic = cyrillicRaw;
                out.append(token);
                prevBufferedSingle = true;
                continue;
            }
            accLatin = null;
            accCyrillic = null;
            prevBufferedSingle = false;
            if ((isProfane(latinRaw, cyrillicRaw) || isProfane(latin, cyrillic)) && !endsWithBypassDigit(token)) {
                appendTokenWithBypass(out, token, true);
            } else {
                out.append(token);
            }
        }
        return out.toString();
    }

    private static void appendTokenWithBypass(StringBuilder out, String token, boolean addDigit) {
        if (!addDigit) {
            out.append(token);
            return;
        }
        int insertAt = token.length();
        while (insertAt > 0 && !isWordChar(token.charAt(insertAt - 1))) {
            insertAt--;
        }
        out.append(token, 0, insertAt).append('1').append(token.substring(insertAt));
    }

    private static boolean endsWithBypassDigit(String token) {
        int end = token.length();
        while (end > 0 && !isWordChar(token.charAt(end - 1))) {
            end--;
        }
        return end > 0 && token.charAt(end - 1) == '1';
    }

    private static boolean isWordChar(char c) {
        // '!' is not a word char here: it is trailing punctuation for insertion purposes
        // even though it decodes to 'i' inside a word ("sh!t").
        return Character.isLetterOrDigit(c) || c == '@' || c == '$' || c == '_';
    }

    /** Prefixes after which a short Russian root still counts as the root itself. */
    private static final String[] RU_PREFIXES = {
            "за", "на", "по", "пере", "вы", "до", "из", "у", "от", "под", "про", "рас", "о", "а"
    };

    /**
     * True when either normalized form hits a profanity root. Russian roots of four
     * letters or fewer only match at the start of the word (optionally after a common
     * prefix like "за-"/"на-"), so clean words that merely contain the letters - such
     * as "неба" (еба), "команда" (манд) or "когда-нибудь" (ебу) - are never flagged.
     * Longer roots match anywhere, covering inflections like "хуесос" inside a word.
     */
    static boolean isProfane(String latin, String cyrillic) {
        if (cyrillic != null) {
            for (String root : RU_ROOTS) {
                if (matchesRussianRoot(cyrillic, root)) {
                    return true;
                }
            }
        }
        if (latin != null) {
            for (String root : EN_ROOTS) {
                if (matchesEnglishRoot(latin, root)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean matchesRussianRoot(String token, String root) {
        if (root.length() > 4) {
            return token.contains(root);
        }
        if (token.startsWith(root)) {
            return true;
        }
        for (String prefix : RU_PREFIXES) {
            if (token.startsWith(prefix) && token.substring(prefix.length()).startsWith(root)) {
                return true;
            }
        }
        return false;
    }

    private static boolean matchesEnglishRoot(String token, String root) {
        if (token.length() < root.length() || !token.startsWith(root)) {
            return false;
        }
        if (root.length() <= EN_SHORT_ROOT_MAX) {
            // Short roots only at word start with a short tail: "asses", "tits" match;
            // "assassin", "titanic", "class" (not at start) do not.
            return token.length() - root.length() <= 2;
        }
        // Longer roots: start-of-word match with a bounded tail (fuck, fucking, fucker, shits...).
        return token.length() - root.length() <= 4;
    }

    /**
     * Letters-only normalized form of a token. When {@code latin} is true, Cyrillic
     * lookalikes fold to Latin and leet symbols decode to letters; otherwise Latin
     * lookalikes fold to Cyrillic.
     */
    static String lettersOnly(String token, boolean latin) {
        StringBuilder sb = new StringBuilder(token.length());
        for (int i = 0; i < token.length(); i++) {
            char c = token.charAt(i);
            char mapped = latin ? toLatin(c) : toCyrillic(c);
            if (mapped != 0) {
                sb.append(mapped);
            }
        }
        return sb.toString();
    }

    private static String collapseRepeats(String s) {
        if (s.length() < 2) {
            return s;
        }
        StringBuilder sb = new StringBuilder(s.length());
        char prev = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c != prev) {
                sb.append(c);
                prev = c;
            }
        }
        return sb.toString();
    }

    /** Lowercase + leet decode + Cyrillic->Latin confusable fold. Returns 0 for non-letters. */
    private static char toLatin(char c) {
        char decoded = decodeLeet(c);
        if (decoded != 0) {
            c = decoded;
        }
        c = Character.toLowerCase(c);
        return switch (c) {
            case 'а' -> 'a';
            case 'б' -> 'b';
            case 'в' -> 'b';
            case 'г' -> 'g';
            case 'д' -> 'd';
            case 'е', 'ё' -> 'e';
            case 'з' -> 'z';
            case 'и' -> 'n';
            case 'к' -> 'k';
            case 'л' -> 'l';
            case 'м' -> 'm';
            case 'н' -> 'h';
            case 'о' -> 'o';
            case 'п' -> 'n';
            case 'р' -> 'p';
            case 'с' -> 'c';
            case 'т' -> 't';
            case 'у' -> 'u';
            case 'ф' -> 'f';
            case 'х' -> 'x';
            case 'й' -> 'i';
            case 'ы' -> 'y';
            case 'ж' -> 'w';
            case 'ц' -> 'u';
            case 'ч' -> '4';
            case 'ш' -> 'w';
            case 'щ' -> 'w';
            case 'ъ', 'ь', 'э' -> 'e';
            case 'ю' -> 'y';
            case 'я' -> 'r';
            default -> (c >= 'a' && c <= 'z') ? c : 0;
        };
    }

    /** Lowercase + leet decode + Latin->Cyrillic confusable fold. Returns 0 for non-letters. */
    private static char toCyrillic(char c) {
        char decoded = decodeLeet(c);
        if (decoded != 0) {
            c = decoded;
        }
        c = Character.toLowerCase(c);
        if (c >= 'а' && c <= 'я') {
            return c == 'ё' ? 'е' : c;
        }
        return switch (c) {
            case 'a' -> 'а';
            case 'b' -> 'в';
            case 'c' -> 'с';
            case 'd' -> 'д';
            case 'e' -> 'е';
            case 'f' -> 'ф';
            case 'g' -> 'г';
            case 'h' -> 'н';
            case 'i' -> 'и';
            case 'j' -> 'й';
            case 'k' -> 'к';
            case 'l' -> 'л';
            case 'm' -> 'м';
            case 'n' -> 'п';
            case 'o' -> 'о';
            case 'p' -> 'р';
            case 'q' -> 'к';
            case 'r' -> 'г';
            case 's' -> 'с';
            case 't' -> 'т';
            case 'u' -> 'у';
            case 'v' -> 'в';
            case 'w' -> 'в';
            case 'x' -> 'х';
            case 'y' -> 'у';
            case 'z' -> 'з';
            default -> 0;
        };
    }

    private static char decodeLeet(char c) {
        return switch (c) {
            case '0' -> 'o';
            case '1' -> 'i';
            case '3' -> 'e';
            case '4' -> 'a';
            case '7' -> 't';
            case '@' -> 'a';
            case '$' -> 's';
            case '!' -> 'i';
            default -> 0;
        };
    }
}
