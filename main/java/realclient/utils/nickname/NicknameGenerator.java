package realclient.utils.nickname;

import java.util.Collections;
import java.util.Locale;
import java.util.Random;
import java.util.Set;
import java.util.regex.Pattern;

public final class NicknameGenerator {
    private static final int MIN_LENGTH = 3;
    private static final int MAX_LENGTH = 16;
    private static final int MAX_ATTEMPTS = 4096;
    private static final Pattern VALID_NICK =
            Pattern.compile("[A-Za-z0-9_]{3,16}");

    private NicknameGenerator() {
    }

    public static String generate(Random random) {
        return generateUnique(random, Collections.emptySet());
    }

    public static String generateUnique(Random random, Set<String> existingLowercase) {
        if (random == null) throw new IllegalArgumentException("random");

        Set<String> normalizedExisting = existingLowercase == null
                ? Collections.emptySet()
                : existingLowercase;

        NicknameCorpus corpus = NicknameCorpus.get();
        for (int attempt = 0; attempt < MAX_ATTEMPTS; attempt++) {
            String nickname = generateCandidate(random, corpus);
            if (!VALID_NICK.matcher(nickname).matches()) continue;

            String normalized = nickname.toLowerCase(Locale.ROOT);
            if (!normalizedExisting.contains(normalized)
                    && !corpus.isRegistered(normalized)) {
                return nickname;
            }
        }
        throw new IllegalStateException(
                "Unable to generate a nickname absent from the corpus");
    }

    private static String generateCandidate(Random random, NicknameCorpus corpus) {
        int form = random.nextInt(100);
        if (form < 78) {
            return compoundCandidate(random, corpus);
        }
        return mutatedCandidate(random, corpus);
    }

    private static String compoundCandidate(Random random, NicknameCorpus corpus) {
        String first = corpus.randomPrefix(random);
        String second = corpus.randomSuffix(random);
        if (first.equals(second)) return "";

        int style = random.nextInt(100);
        String nickname;
        if (style < corpus.underscoreChance()) {
            nickname = styleFirst(first, random) + "_"
                    + styleFirst(second, random);
        } else if (style < corpus.underscoreChance() + corpus.camelCaseChance()) {
            nickname = styleFirst(first, random) + capitalize(second);
        } else {
            nickname = styleFirst(first, random) + second;
        }
        return maybeAddCorpusDigits(nickname, random, corpus, false);
    }

    private static String mutatedCandidate(Random random, NicknameCorpus corpus) {
        String stem = corpus.randomStem(random);
        String result;
        switch (random.nextInt(5)) {
            case 0 -> result = "x" + stem;
            case 1 -> result = stem + "x";
            case 2 -> result = applyOneLeet(stem, random);
            case 3 -> result = doubleOneLetter(stem, random);
            default -> result = "i" + stem;
        }
        return maybeAddCorpusDigits(styleFirst(result, random), random, corpus, false);
    }

    private static String maybeAddCorpusDigits(
            String value,
            Random random,
            NicknameCorpus corpus,
            boolean forced
    ) {
        if (!forced && random.nextInt(100) >= corpus.trailingDigitChance()) {
            return value;
        }
        return appendDigits(value, random, corpus);
    }

    private static String appendDigits(
            String value,
            Random random,
            NicknameCorpus corpus
    ) {
        int available = MAX_LENGTH - value.length();
        if (available <= 0) return value;
        int count = Math.min(available, corpus.randomTrailingDigitCount(random));
        StringBuilder result = new StringBuilder(value);
        for (int i = 0; i < count; i++) {
            result.append(random.nextInt(10));
        }
        return result.toString();
    }

    private static String applyOneLeet(String value, Random random) {
        int[] positions = new int[value.length()];
        int count = 0;
        for (int i = 0; i < value.length(); i++) {
            if (leet(value.charAt(i)) != 0) positions[count++] = i;
        }
        if (count == 0) return value + "x";
        int index = positions[random.nextInt(count)];
        StringBuilder result = new StringBuilder(value);
        result.setCharAt(index, leet(result.charAt(index)));
        return result.toString();
    }

    private static String doubleOneLetter(String value, Random random) {
        if (value.length() >= MAX_LENGTH) return value;
        int index = random.nextInt(value.length());
        return value.substring(0, index) + value.charAt(index)
                + value.substring(index);
    }

    private static String styleFirst(String value, Random random) {
        int roll = random.nextInt(100);
        if (roll < 58) return value;
        if (roll < 88) return capitalize(value);
        return value.toUpperCase(Locale.ROOT);
    }

    private static String capitalize(String value) {
        return Character.toUpperCase(value.charAt(0)) + value.substring(1);
    }

    private static char leet(char value) {
        return switch (Character.toLowerCase(value)) {
            case 'a' -> '4';
            case 'e' -> '3';
            case 'i', 'l' -> '1';
            case 'o' -> '0';
            case 's' -> '5';
            case 't' -> '7';
            default -> 0;
        };
    }

}
