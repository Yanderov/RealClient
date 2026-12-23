package realclient.utils.nickname;

import java.io.BufferedReader;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;

final class NicknameCorpus {
    private static final int MAGIC = 0x564E4246;
    private static final int VERSION = 1;
    private static final String RESOURCE_ROOT = "/assets/realclient/nicknames/";

    private final byte[] registeredBits;
    private final int bitCount;
    private final int hashCount;
    private final WeightedPicker stems;
    private final WeightedPicker prefixes;
    private final WeightedPicker suffixes;
    private final int underscoreChance;
    private final int trailingDigitChance;
    private final int camelCaseChance;
    private final double averageTrailingDigits;

    private NicknameCorpus() {
        BloomData bloom = loadBloom();
        StemData stemData = loadStems();
        this.registeredBits = bloom.bits;
        this.bitCount = bloom.bitCount;
        this.hashCount = bloom.hashCount;
        this.stems = WeightedPicker.create(stemData.stems, WeightKind.TOTAL);
        this.prefixes = WeightedPicker.create(stemData.stems, WeightKind.PREFIX);
        this.suffixes = WeightedPicker.create(stemData.stems, WeightKind.SUFFIX);
        this.underscoreChance = percentage(stemData.withUnderscore,
                stemData.validNicknames);
        this.trailingDigitChance = percentage(stemData.withTrailingDigits,
                stemData.validNicknames);
        this.camelCaseChance = percentage(stemData.withCamelCase,
                stemData.validNicknames);
        this.averageTrailingDigits = stemData.withTrailingDigits == 0
                ? 3.0
                : (double) stemData.trailingDigitTotal
                        / stemData.withTrailingDigits;
    }

    static NicknameCorpus get() {
        return Holder.INSTANCE;
    }

    String randomStem(Random random) {
        return stems.pick(random);
    }

    String randomPrefix(Random random) {
        return prefixes.pick(random);
    }

    String randomSuffix(Random random) {
        return suffixes.pick(random);
    }

    int underscoreChance() {
        return underscoreChance;
    }

    int trailingDigitChance() {
        return trailingDigitChance;
    }

    int camelCaseChance() {
        return camelCaseChance;
    }

    int randomTrailingDigitCount(Random random) {
        int roundedAverage = Math.max(2, Math.min(4,
                (int) Math.round(averageTrailingDigits)));
        int roll = random.nextInt(100);
        if (roll < 12) return 1;
        if (roll < 38) return 2;
        if (roll < 74) return roundedAverage;
        return 4;
    }

    boolean isRegistered(String nickname) {
        String normalized = nickname.toLowerCase(Locale.ROOT);
        long first = hash64(normalized, 0x243F6A8885A308D3L);
        long second = hash64(normalized, 0x13198A2E03707344L) | 1L;
        for (int i = 0; i < hashCount; i++) {
            int bit = (int) ((first + i * second) & (bitCount - 1L));
            if ((registeredBits[bit >>> 3] & (1 << (bit & 7))) == 0) {
                return false;
            }
        }
        return true;
    }

    private static BloomData loadBloom() {
        try (InputStream raw = openResource("registered.bloom");
             DataInputStream input = new DataInputStream(raw)) {
            int magic = input.readInt();
            int version = input.readInt();
            int bitCount = input.readInt();
            int hashCount = input.readInt();
            input.readLong();
            int byteLength = input.readInt();
            if (magic != MAGIC || version != VERSION
                    || bitCount <= 0 || Integer.bitCount(bitCount) != 1
                    || hashCount <= 0 || byteLength != bitCount >>> 3) {
                throw new IOException("Invalid registered nickname filter");
            }
            byte[] bits = input.readNBytes(byteLength);
            if (bits.length != byteLength) {
                throw new IOException("Truncated registered nickname filter");
            }
            return new BloomData(bits, bitCount, hashCount);
        } catch (IOException exception) {
            throw new IllegalStateException(
                    "Unable to load registered nickname filter", exception);
        }
    }

    private static StemData loadStems() {
        List<Stem> stems = new ArrayList<>(8192);
        long valid = 0;
        long underscores = 0;
        long trailingDigits = 0;
        long camelCase = 0;
        long trailingDigitTotal = 0;

        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                openResource("stems.tsv"), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.startsWith("# ")) {
                    String[] header = line.substring(2).split("=", 2);
                    if (header.length != 2) continue;
                    long value = Long.parseLong(header[1]);
                    switch (header[0]) {
                        case "valid" -> valid = value;
                        case "underscore" -> underscores = value;
                        case "trailing_digits" -> trailingDigits = value;
                        case "camel_case" -> camelCase = value;
                        case "trailing_digit_total" -> trailingDigitTotal = value;
                        default -> {
                        }
                    }
                    continue;
                }

                String[] columns = line.split("\t");
                if (columns.length != 4) continue;
                stems.add(new Stem(columns[0],
                        Integer.parseInt(columns[1]),
                        Integer.parseInt(columns[2]),
                        Integer.parseInt(columns[3])));
            }
        } catch (IOException | NumberFormatException exception) {
            throw new IllegalStateException(
                    "Unable to load nickname corpus model", exception);
        }

        if (valid <= 0 || stems.isEmpty()) {
            throw new IllegalStateException("Nickname corpus model is empty");
        }
        return new StemData(stems, valid, underscores, trailingDigits,
                camelCase, trailingDigitTotal);
    }

    private static InputStream openResource(String name) throws IOException {
        InputStream stream = NicknameCorpus.class.getResourceAsStream(
                RESOURCE_ROOT + name);
        if (stream == null) {
            throw new IOException("Missing resource: " + RESOURCE_ROOT + name);
        }
        return stream;
    }

    private static int percentage(long part, long total) {
        return total == 0 ? 0 : (int) Math.round(part * 100.0 / total);
    }

    private static long hash64(String value, long seed) {
        long hash = seed ^ 0xCBF29CE484222325L;
        for (int i = 0; i < value.length(); i++) {
            hash ^= value.charAt(i);
            hash *= 0x100000001B3L;
        }
        hash ^= hash >>> 33;
        hash *= 0xFF51AFD7ED558CCDL;
        hash ^= hash >>> 33;
        hash *= 0xC4CEB9FE1A85EC53L;
        return hash ^ hash >>> 33;
    }

    private enum WeightKind {
        TOTAL,
        PREFIX,
        SUFFIX
    }

    private record BloomData(byte[] bits, int bitCount, int hashCount) {
    }

    private record Stem(String value, int total, int prefix, int suffix) {
        int weight(WeightKind kind) {
            return switch (kind) {
                case TOTAL -> total;
                case PREFIX -> prefix;
                case SUFFIX -> suffix;
            };
        }
    }

    private record StemData(
            List<Stem> stems,
            long validNicknames,
            long withUnderscore,
            long withTrailingDigits,
            long withCamelCase,
            long trailingDigitTotal
    ) {
    }

    private static final class WeightedPicker {
        private final String[] values;
        private final int[] cumulativeWeights;
        private final int totalWeight;

        private WeightedPicker(
                String[] values,
                int[] cumulativeWeights,
                int totalWeight
        ) {
            this.values = values;
            this.cumulativeWeights = cumulativeWeights;
            this.totalWeight = totalWeight;
        }

        static WeightedPicker create(List<Stem> source, WeightKind kind) {
            List<Stem> usable = source.stream()
                    .filter(stem -> stem.weight(kind) > 0)
                    .toList();
            if (usable.isEmpty()) {
                throw new IllegalStateException("Empty nickname stem category: " + kind);
            }

            String[] values = new String[usable.size()];
            int[] cumulative = new int[usable.size()];
            int total = 0;
            for (int i = 0; i < usable.size(); i++) {
                Stem stem = usable.get(i);
                values[i] = stem.value;
                total += Math.max(1, (int) Math.round(
                        Math.sqrt(stem.weight(kind))));
                cumulative[i] = total;
            }
            return new WeightedPicker(values, cumulative, total);
        }

        String pick(Random random) {
            int target = random.nextInt(totalWeight) + 1;
            int low = 0;
            int high = cumulativeWeights.length - 1;
            while (low < high) {
                int middle = (low + high) >>> 1;
                if (cumulativeWeights[middle] < target) {
                    low = middle + 1;
                } else {
                    high = middle;
                }
            }
            return values[low];
        }
    }

    private static final class Holder {
        private static final NicknameCorpus INSTANCE = new NicknameCorpus();
    }
}
