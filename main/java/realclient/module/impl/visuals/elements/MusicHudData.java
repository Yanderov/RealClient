package realclient.module.impl.visuals.elements;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;

import java.io.ByteArrayInputStream;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

public final class MusicHudData {
    private static final Identifier ARTWORK_ID = Identifier.of("realclient", "music/artwork.png");
    // The Windows media-session backend is queried through the system Now Playing service;
    // polling it every 2 s kept that service pegged while the client ran. Poll fast (2 s)
    // only while something is actually playing so track changes are caught promptly, and
    // back off to 15 s when idle — the fixed 15 s poll missed track changes for up to 15 s.
    private static final long POLL_ACTIVE_MS = 2000L;
    private static final long POLL_IDLE_MS = 15000L;
    private static final int MAX_ARTWORK_SIDE = 4096;
    private static final int ARTWORK_TEXTURE_SIDE = 160;
    private static final long MAX_ARTWORK_PIXELS = 16_777_216L;
    private static final int DEFAULT_ACCENT = 0xFFFFFFFF;

    private static final Object POLL_LOCK = new Object();
    private static final AtomicReference<PendingArtwork> PENDING_ARTWORK = new AtomicReference<>();
    private static final ScheduledExecutorService POLLER = Executors.newSingleThreadScheduledExecutor(new MediaThreadFactory());
    private static volatile boolean pollingEnabled;
    private static ScheduledFuture<?> pollingTask;

    private static volatile Snapshot snapshot = Snapshot.EMPTY;
    private static final Object PROBE_LOCK = new Object();
    private static final ExecutorService PROBE_READER = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "RealClient-MediaProbe-Reader");
        thread.setDaemon(true);
        return thread;
    });
    private static Process probeProcess;
    private static BufferedReader probeOut;
    private static PrintWriter probeIn;
    private static volatile String requestedArtworkTrackKey = "";

    private static Identifier artwork;
    private static String artworkTrackKey = "";
    private static int artworkHash;
    private static int artworkAccent = DEFAULT_ACCENT;

    private MusicHudData() {
    }

    public static Snapshot get() {
        if (pollingEnabled) {
            startPolling();
            uploadPendingArtwork();
        }

        Snapshot current = snapshot;
        Identifier currentArtwork = current.trackKey().equals(artworkTrackKey) ? artwork : null;
        int currentAccent = currentArtwork != null ? artworkAccent : DEFAULT_ACCENT;
        return current.withArtwork(currentArtwork, currentAccent);
    }

    private static void startPolling() {
        if (!pollingEnabled) return;
        synchronized (POLL_LOCK) {
            if (pollingEnabled && (pollingTask == null || pollingTask.isCancelled() || pollingTask.isDone())) {
                pollingTask = POLLER.schedule(MusicHudData::pollCycle, 0L, TimeUnit.MILLISECONDS);
            }
        }
    }

    private static void pollCycle() {
        refreshSafely();
        synchronized (POLL_LOCK) {
            if (!pollingEnabled) return;
            long delay = snapshot.playing() ? POLL_ACTIVE_MS : POLL_IDLE_MS;
            pollingTask = POLLER.schedule(MusicHudData::pollCycle, delay, TimeUnit.MILLISECONDS);
        }
    }

    public static void setPollingEnabled(boolean enabled) {
        synchronized (POLL_LOCK) {
            if (pollingEnabled == enabled) return;
            pollingEnabled = enabled;
            if (enabled) {
                startPolling();
                return;
            }
            if (pollingTask != null) {
                pollingTask.cancel(false);
                pollingTask = null;
            }
            stopProbe();
            requestedArtworkTrackKey = "";
            snapshot = Snapshot.EMPTY;
            PENDING_ARTWORK.set(null);
        }
    }

    private static void refreshSafely() {
        if (!pollingEnabled) return;
        try {
            refresh();
        } catch (Throwable ignored) {
            publishEmpty();
        }
    }

    private static void refresh() {
        String response = probeRequest("POLL");
        if (response == null || response.equals("EMPTY") || response.startsWith("ERR")) {
            publishEmpty();
            return;
        }
        JsonObject json;
        try {
            json = JsonParser.parseString(response).getAsJsonObject();
        } catch (Throwable ignored) {
            publishEmpty();
            return;
        }
        String title = safeText(json.has("title") ? json.get("title").getAsString() : "");
        String artist = safeText(json.has("artist") ? json.get("artist").getAsString() : "");
        if (title.isBlank()) {
            publishEmpty();
            return;
        }
        boolean playing = json.has("playing") && json.get("playing").getAsBoolean();
        long duration = secondsToMillis(json.has("duration") ? json.get("duration").getAsLong() : 0L);
        long position = Math.min(duration > 0L ? duration : Long.MAX_VALUE,
                secondsToMillis(json.has("position") ? json.get("position").getAsLong() : 0L));
        long sampledAt = System.currentTimeMillis();
        String trackKey = title + '\u0000' + artist + '\u0000' + duration;
        if (!trackKey.equals(requestedArtworkTrackKey)) {
            requestedArtworkTrackKey = trackKey;
            byte[] png = probeArtwork();
            PENDING_ARTWORK.set(new PendingArtwork(trackKey, png, png == null ? 0 : Arrays.hashCode(png)));
        }
        snapshot = new Snapshot(title, artist, position, duration, playing, null,
                DEFAULT_ACCENT, sampledAt, trackKey);
    }

    private static byte[] probeArtwork() {
        Path tmp = null;
        try {
            tmp = Files.createTempFile("realclient-artwork-", ".png");
            String response = probeRequest("ART " + tmp.toAbsolutePath());
            if (response == null || !response.startsWith("OK")) return null;
            return Files.readAllBytes(tmp);
        } catch (Throwable ignored) {
            return null;
        } finally {
            if (tmp != null) {
                try {
                    Files.deleteIfExists(tmp);
                } catch (Throwable ignored) {
                }
            }
        }
    }

    /** Sends one command to the probe subprocess and reads one response line (5s timeout). */
    private static String probeRequest(String command) {
        synchronized (PROBE_LOCK) {
            if (!ensureProbeLocked()) return null;
            try {
                probeIn.println(command);
                probeIn.flush();
                Future<String> reading = PROBE_READER.submit(() -> probeOut.readLine());
                String line = reading.get(5L, TimeUnit.SECONDS);
                if (line == null) {
                    stopProbeLocked();
                    return null;
                }
                return line.trim();
            } catch (Throwable ignored) {
                stopProbeLocked();
                return null;
            }
        }
    }

    private static boolean ensureProbeLocked() {
        if (probeProcess != null && probeProcess.isAlive() && probeIn != null && probeOut != null) return true;
        stopProbeLocked();
        try {
            String javaBin = System.getProperty("java.home") + "/bin/java";
            String classpath = probeClasspath();
            ProcessBuilder builder = new ProcessBuilder(javaBin, "-cp", classpath,
                    "realclient.module.impl.visuals.elements.MediaProbeMain");
            builder.redirectError(ProcessBuilder.Redirect.DISCARD);
            probeProcess = builder.start();
            probeIn = new PrintWriter(new OutputStreamWriter(probeProcess.getOutputStream(), StandardCharsets.UTF_8), true);
            probeOut = new BufferedReader(new InputStreamReader(probeProcess.getInputStream(), StandardCharsets.UTF_8));
            return true;
        } catch (Throwable ignored) {
            stopProbeLocked();
            return false;
        }
    }

    private static String probeClasspath() {
        StringBuilder cp = new StringBuilder();
        try {
            Path code = Path.of(MusicHudData.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            cp.append(code.toAbsolutePath());
            // MediaPlayerInfo + JNA ship as nested jars inside our mod jar; a plain
            // java -cp child process cannot see nested jars, so extract them once.
            try (java.util.zip.ZipFile zip = new java.util.zip.ZipFile(code.toFile())) {
                Path outDir = Path.of(System.getProperty("java.io.tmpdir", "."), "realclient-probe-libs");
                java.util.Enumeration<? extends java.util.zip.ZipEntry> entries = zip.entries();
                while (entries.hasMoreElements()) {
                    java.util.zip.ZipEntry entry = entries.nextElement();
                    String name = entry.getName();
                    if (!name.startsWith("META-INF/jars/") || entry.isDirectory()) continue;
                    String file = name.substring("META-INF/jars/".length());
                    if (!file.contains("media-player-info") && !file.contains("jna")) continue;
                    Path target = outDir.resolve(file);
                    if (!Files.isRegularFile(target) || Files.size(target) != entry.getSize()) {
                        Files.createDirectories(outDir);
                        try (java.io.InputStream in = zip.getInputStream(entry)) {
                            Files.copy(in, target, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                        }
                    }
                    cp.append(java.io.File.pathSeparator).append(target.toAbsolutePath());
                }
            }
        } catch (Throwable ignored) {
        }
        String existing = System.getProperty("java.class.path", "");
        if (!existing.isBlank()) {
            if (cp.length() > 0) cp.append(java.io.File.pathSeparator);
            cp.append(existing);
        }
        return cp.toString();
    }

    private static void stopProbeLocked() {
        try {
            if (probeIn != null) {
                probeIn.println("QUIT");
                probeIn.flush();
            }
        } catch (Throwable ignored) {
        }
        try {
            if (probeProcess != null) probeProcess.destroy();
        } catch (Throwable ignored) {
        }
        probeProcess = null;
        probeIn = null;
        probeOut = null;
    }

    private static void stopProbe() {
        synchronized (PROBE_LOCK) {
            stopProbeLocked();
        }
    }

    private static void publishEmpty() {
        requestedArtworkTrackKey = "";
        snapshot = Snapshot.EMPTY;
        PENDING_ARTWORK.set(PendingArtwork.CLEAR);
    }

    public static void previous() {
        submitControl(Control.PREVIOUS);
    }

    public static void playPause() {
        submitControl(Control.PLAY_PAUSE);
    }

    public static void next() {
        submitControl(Control.NEXT);
    }

    private static void submitControl(Control control) {
        if (!pollingEnabled) return;
        startPolling();
        POLLER.execute(() -> {
            probeRequest("CTRL " + control.name());
            refreshSafely();
        });
    }

    private static String safeText(String value) {
        return value == null ? "" : value.strip();
    }

    private static long secondsToMillis(long seconds) {
        if (seconds <= 0L) return 0L;
        if (seconds >= Long.MAX_VALUE / 1000L) return Long.MAX_VALUE;
        return seconds * 1000L;
    }

    private static void uploadPendingArtwork() {
        PendingArtwork pending = PENDING_ARTWORK.getAndSet(null);
        if (pending == null) return;

        Snapshot current = snapshot;
        if (!pending.trackKey().equals(current.trackKey())) return;

        byte[] png = pending.png();
        if (png == null || png.length == 0) {
            clearArtwork();
            artworkTrackKey = pending.trackKey();
            return;
        }

        if (artwork != null && artworkHash == pending.hash()) {
            artworkTrackKey = pending.trackKey();
            return;
        }

        NativeImage image = null;
        try {
            image = NativeImage.read(new ByteArrayInputStream(png));
            int width = image.getWidth();
            int height = image.getHeight();
            if (width <= 0 || height <= 0 || width > MAX_ARTWORK_SIDE || height > MAX_ARTWORK_SIDE
                    || (long) width * height > MAX_ARTWORK_PIXELS) {
                image.close();
                clearArtwork();
                artworkTrackKey = pending.trackKey();
                return;
            }

            int accent = averageColor(image);
            // Covers come as 300-640 px and are drawn ~40-80 px wide. Plain linear sampling at that
            // minification skips most pixels, so the cover looked pixelated and its edges torn. Shrink it
            // once with a proper (STB) resample to about twice the largest drawn size.
            int side = Math.max(width, height);
            if (side > ARTWORK_TEXTURE_SIDE) {
                float ratio = ARTWORK_TEXTURE_SIDE / (float) side;
                NativeImage scaled = new NativeImage(Math.max(1, Math.round(width * ratio)),
                        Math.max(1, Math.round(height * ratio)), false);
                image.resizeSubRectTo(0, 0, width, height, scaled);
                image.close();
                image = scaled;
            }
            MinecraftClient client = MinecraftClient.getInstance();
            client.getTextureManager().destroyTexture(ARTWORK_ID);
            client.getTextureManager().registerTexture(ARTWORK_ID,
                    new NativeImageBackedTexture(() -> "realclient_music_artwork", image));
            image = null;

            artwork = ARTWORK_ID;
            artworkTrackKey = pending.trackKey();
            artworkHash = pending.hash();
            artworkAccent = accent;
        } catch (Throwable ignored) {
            if (image != null) image.close();
            clearArtwork();
            artworkTrackKey = pending.trackKey();
        }
    }

    private static int averageColor(NativeImage image) {
        int width = image.getWidth();
        int height = image.getHeight();
        int step = Math.max(1, Math.min(width, height) / 32);
        long red = 0L;
        long green = 0L;
        long blue = 0L;
        long weight = 0L;

        for (int y = 0; y < height; y += step) {
            for (int x = 0; x < width; x += step) {
                int argb = image.getColorArgb(x, y);
                int alpha = argb >>> 24;
                if (alpha < 24) continue;
                red += ((argb >>> 16) & 0xFFL) * alpha;
                green += ((argb >>> 8) & 0xFFL) * alpha;
                blue += (argb & 0xFFL) * alpha;
                weight += alpha;
            }
        }

        if (weight == 0L) return DEFAULT_ACCENT;
        return 0xFF000000
                | ((int) (red / weight) << 16)
                | ((int) (green / weight) << 8)
                | (int) (blue / weight);
    }

    private static void clearArtwork() {
        if (artwork != null) {
            try {
                MinecraftClient.getInstance().getTextureManager().destroyTexture(ARTWORK_ID);
            } catch (Throwable ignored) {
            }
        }
        artwork = null;
        artworkHash = 0;
        artworkAccent = DEFAULT_ACCENT;
    }

    private record PendingArtwork(String trackKey, byte[] png, int hash) {
        private static final PendingArtwork CLEAR = new PendingArtwork("", null, 0);
    }

    private enum Control {
        PREVIOUS,
        PLAY_PAUSE,
        NEXT
    }

    private static final class MediaThreadFactory implements ThreadFactory {
        @Override
        public Thread newThread(Runnable task) {
            Thread thread = new Thread(task, "RealClient-MediaInfo");
            thread.setDaemon(true);
            thread.setPriority(Thread.MIN_PRIORITY);
            return thread;
        }
    }

    public record Snapshot(String title, String artist, long positionMs, long durationMs, boolean playing,
                           Identifier artwork, int accentColor, long sampledAtMs, String trackKey) {
        public static final Snapshot EMPTY = new Snapshot("", "", 0L, 0L, false, null,
                DEFAULT_ACCENT, 0L, "");

        public boolean available() {
            return title != null && !title.isBlank();
        }

        public long estimatedPositionMs() {
            if (!playing || sampledAtMs <= 0L) return positionMs;
            long estimate = positionMs + Math.max(0L, System.currentTimeMillis() - sampledAtMs);
            return durationMs > 0L ? Math.min(durationMs, estimate) : estimate;
        }

        public float progress() {
            return durationMs <= 0L ? 0f : Math.min(1f, estimatedPositionMs() / (float) durationMs);
        }

        public String time() {
            if (durationMs <= 0L) return "--:--";
            return format(estimatedPositionMs()) + " / " + format(durationMs);
        }

        public String positionTime() {
            return durationMs <= 0L ? "--:--" : format(estimatedPositionMs());
        }

        public String durationTime() {
            return durationMs <= 0L ? "--:--" : format(durationMs);
        }

        public String remainingTime() {
            if (durationMs <= 0L) return "--:--";
            return "-" + format(Math.max(0L, durationMs - estimatedPositionMs()));
        }

        private Snapshot withArtwork(Identifier image, int color) {
            return new Snapshot(title, artist, positionMs, durationMs, playing, image, color, sampledAtMs, trackKey);
        }

        private static String format(long ms) {
            long totalSeconds = Math.max(0L, ms / 1000L);
            long minutes = totalSeconds / 60L;
            long seconds = totalSeconds % 60L;
            return minutes + ":" + (seconds < 10 ? "0" : "") + seconds;
        }
    }
}
