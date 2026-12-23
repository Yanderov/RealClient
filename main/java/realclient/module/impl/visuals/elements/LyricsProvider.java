package realclient.module.impl.visuals.elements;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Time-synced lyrics for the music HUD, looked up on lrclib.net by artist, title and duration.
 * Only the track name, artist and length are sent. Lookups run on a background thread and are cached per track.
 */
public final class LyricsProvider {
    private static final Pattern LRC_LINE = Pattern.compile("\\[(\\d{1,3}):(\\d{2})(?:[.:](\\d{1,3}))?]");
    private static final Map<String, Lyrics> CACHE = new ConcurrentHashMap<>();
    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "RealClient-Lyrics");
        thread.setDaemon(true);
        return thread;
    });
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

    public record Line(long timeMs, String text) {
    }

    public static final class Lyrics {
        public static final Lyrics LOADING = new Lyrics(List.of(), true);
        public static final Lyrics NONE = new Lyrics(List.of(), false);

        private final List<Line> lines;
        private final boolean loading;

        Lyrics(List<Line> lines, boolean loading) {
            this.lines = lines;
            this.loading = loading;
        }

        public boolean loading() {
            return loading;
        }

        public boolean available() {
            return !lines.isEmpty();
        }

        public List<Line> lines() {
            return lines;
        }

        /** Index of the line being sung at this position, -1 before the first line. */
        public int indexAt(long positionMs) {
            int low = 0;
            int high = lines.size() - 1;
            int result = -1;
            while (low <= high) {
                int mid = (low + high) >>> 1;
                if (lines.get(mid).timeMs() <= positionMs) {
                    result = mid;
                    low = mid + 1;
                } else {
                    high = mid - 1;
                }
            }
            return result;
        }
    }

    private LyricsProvider() {
    }

    public static Lyrics get(String trackKey, String title, String artist, long durationMs) {
        if (trackKey == null || title == null || title.isBlank()) return Lyrics.NONE;
        Lyrics cached = CACHE.get(trackKey);
        if (cached != null) return cached;
        if (CACHE.putIfAbsent(trackKey, Lyrics.LOADING) != null) return CACHE.get(trackKey);
        EXECUTOR.execute(() -> {
            Lyrics result = Lyrics.NONE;
            try {
                result = fetch(title, artist == null ? "" : artist, durationMs);
            } catch (Exception ignored) {
            }
            CACHE.put(trackKey, result);
        });
        return Lyrics.LOADING;
    }

    private static Lyrics fetch(String title, String artist, long durationMs) throws Exception {
        String direct = "https://lrclib.net/api/get?track_name=" + enc(title) + "&artist_name=" + enc(artist)
                + (durationMs > 0 ? "&duration=" + Math.round(durationMs / 1000.0) : "");
        String body = request(direct);
        if (body != null) {
            Lyrics lyrics = parseObject(JsonParser.parseString(body));
            if (lyrics.available()) return lyrics;
        }
        String search = "https://lrclib.net/api/search?q=" + enc((artist + " " + title).trim());
        body = request(search);
        if (body != null) {
            JsonElement root = JsonParser.parseString(body);
            if (root.isJsonArray()) {
                JsonArray array = root.getAsJsonArray();
                Lyrics best = Lyrics.NONE;
                double bestDiff = Double.MAX_VALUE;
                for (JsonElement element : array) {
                    if (!element.isJsonObject()) continue;
                    JsonObject object = element.getAsJsonObject();
                    Lyrics lyrics = parseObject(object);
                    if (!lyrics.available()) continue;
                    double diff = durationMs > 0 && object.has("duration") && !object.get("duration").isJsonNull()
                            ? Math.abs(object.get("duration").getAsDouble() * 1000.0 - durationMs) : 0.0;
                    if (diff < bestDiff) {
                        bestDiff = diff;
                        best = lyrics;
                    }
                }
                return best;
            }
        }
        return Lyrics.NONE;
    }

    private static String request(String url) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(8))
                .header("User-Agent", "RealClient")
                .GET()
                .build();
        HttpResponse<String> response = HTTP.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        return response.statusCode() == 200 ? response.body() : null;
    }

    private static Lyrics parseObject(JsonElement element) {
        if (!element.isJsonObject()) return Lyrics.NONE;
        JsonObject object = element.getAsJsonObject();
        if (!object.has("syncedLyrics") || object.get("syncedLyrics").isJsonNull()) return Lyrics.NONE;
        return parseLrc(object.get("syncedLyrics").getAsString());
    }

    static Lyrics parseLrc(String lrc) {
        List<Line> lines = new ArrayList<>();
        for (String raw : lrc.split("\\r?\\n")) {
            Matcher matcher = LRC_LINE.matcher(raw);
            List<Long> times = new ArrayList<>();
            int end = 0;
            while (matcher.find() && matcher.start() == end) {
                long minutes = Long.parseLong(matcher.group(1));
                long seconds = Long.parseLong(matcher.group(2));
                String fraction = matcher.group(3);
                long millis = 0;
                if (fraction != null) {
                    millis = Long.parseLong((fraction + "00").substring(0, 3));
                }
                times.add(minutes * 60_000L + seconds * 1000L + millis);
                end = matcher.end();
            }
            if (times.isEmpty()) continue;
            String text = raw.substring(end).trim();
            for (long time : times) lines.add(new Line(time, text));
        }
        lines.sort(Comparator.comparingLong(Line::timeMs));
        return lines.isEmpty() ? Lyrics.NONE : new Lyrics(List.copyOf(lines), false);
    }

    private static String enc(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
