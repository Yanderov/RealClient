package realclient.module.impl.visuals.elements;

import com.google.gson.JsonObject;
import dev.redstones.mediaplayerinfo.IMediaSession;
import dev.redstones.mediaplayerinfo.MediaInfo;
import dev.redstones.mediaplayerinfo.MediaPlayerInfo;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * Out-of-process media probe: the Windows media-session backend is native code, and an
 * uncaught C++ exception inside it aborts the whole JVM (hs_err on the poller thread).
 * Running it in this disposable child process keeps a native crash from killing the
 * game — the parent just respawns the probe on the next poll.
 * Protocol (one line in, one line out): POLL / ART &lt;path&gt; / CTRL &lt;name&gt; / QUIT.
 */
public final class MediaProbeMain {
    private static IMediaSession selectedSession;
    private static MediaInfo selectedMedia;

    private MediaProbeMain() {
    }

    public static void main(String[] args) {
        try (BufferedReader in = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8))) {
            String line;
            while ((line = in.readLine()) != null) {
                line = line.trim();
                try {
                    if (line.equals("QUIT")) {
                        return;
                    } else if (line.equals("POLL")) {
                        System.out.println(poll());
                    } else if (line.startsWith("ART ")) {
                        System.out.println(artwork(line.substring(4).trim()));
                    } else if (line.startsWith("CTRL ")) {
                        System.out.println(control(line.substring(5).trim()));
                    } else {
                        System.out.println("ERR unknown command");
                    }
                } catch (Throwable failure) {
                    System.out.println("ERR " + failure);
                }
                System.out.flush();
            }
        } catch (Throwable ignored) {
        }
    }

    private static String poll() {
        List<IMediaSession> sessions;
        try {
            sessions = MediaPlayerInfo.Instance.getMediaSessions();
        } catch (Throwable ignored) {
            selectedSession = null;
            selectedMedia = null;
            return "EMPTY";
        }
        MediaInfo active = null;
        IMediaSession chosen = null;
        if (sessions != null) {
            for (IMediaSession session : sessions) {
                MediaInfo candidate;
                try {
                    candidate = session.getMedia();
                } catch (Throwable ignored) {
                    continue;
                }
                if (candidate == null || candidate.getTitle() == null || candidate.getTitle().isBlank()) continue;
                if (active == null || candidate.getPlaying()) {
                    active = candidate;
                    chosen = session;
                }
                if (candidate.getPlaying()) break;
            }
        }
        if (active == null) {
            selectedSession = null;
            selectedMedia = null;
            return "EMPTY";
        }
        selectedSession = chosen;
        selectedMedia = active;
        JsonObject json = new JsonObject();
        json.addProperty("title", active.getTitle());
        json.addProperty("artist", active.getArtist() == null ? "" : active.getArtist());
        json.addProperty("playing", active.getPlaying());
        json.addProperty("duration", active.getDuration());
        json.addProperty("position", active.getPosition());
        return json.toString();
    }

    private static String artwork(String path) {
        try {
            if (selectedMedia == null) poll();
            if (selectedMedia == null) return "ERR no media";
            byte[] png = selectedMedia.getArtworkPng();
            if (png == null || png.length == 0) return "ERR empty";
            Files.write(Path.of(path), png);
            return "OK " + png.length;
        } catch (Throwable failure) {
            return "ERR " + failure;
        }
    }

    private static String control(String name) {
        try {
            if (selectedSession == null) poll();
            if (selectedSession == null) return "ERR no session";
            switch (name) {
                case "PREVIOUS" -> selectedSession.previous();
                case "PLAY_PAUSE" -> selectedSession.playPause();
                case "NEXT" -> selectedSession.next();
                default -> {
                    return "ERR unknown control";
                }
            }
            return "OK";
        } catch (Throwable failure) {
            return "ERR " + failure;
        }
    }
}
