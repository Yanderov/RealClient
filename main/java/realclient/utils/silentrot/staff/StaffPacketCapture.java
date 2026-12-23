package realclient.utils.silentrot.staff;

import io.netty.buffer.ByteBuf;
import java.net.SocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class StaffPacketCapture {

    private static final Pattern TOKEN = Pattern.compile("(?<![A-Za-z0-9_])[A-Za-z0-9_]{3,16}(?![A-Za-z0-9_])");

    private static Session session;

    private static final Pattern FORMATTING = Pattern.compile("§[0-9a-fk-orx]", 2);

    public static synchronized boolean watching(SocketAddress socketAddress) {
        return session != null && session.remote.equals(socketAddress);
    }

    public static void capture(SocketAddress socketAddress, String channel, ByteBuf byteBuf, int var3, int bytes2) {
        if (watching(socketAddress)) {
            int var5 = Math.min(16384, Math.max(0, bytes2));
            byte[] bytes = new byte[var5];
            byteBuf.getBytes(var3, bytes);
            offer(socketAddress, new Observation(
                "Plugin", 
                channel, 
                namesIn(new String(bytes, StandardCharsets.UTF_8)), 
                bytes2, 
                System.nanoTime() / 1000000L));
        }
    }

    public static Set<String> namesIn(String var0) {
        LinkedHashSet<String> set = new LinkedHashSet();
        if (var0 == null) {
            return set;
        } else {
            String var2 = var0.length() > 16384 ? var0.substring(0, 16384) : var0;
            Matcher matcher = TOKEN.matcher(FORMATTING.matcher(var2).replaceAll(""));
            while (matcher.find()) {
                if (StaffNameRegistry.contains(matcher.group())) {
                    set.add(matcher.group());
                }
            }
            return Set.copyOf(set);
        }
    }

    private StaffPacketCapture() {
    }

    public static synchronized void offer(SocketAddress socketAddress, Observation observation) {
        if (watching(socketAddress)) {
            if (session.queue.size() >= 128) {
                session.dropped++;
            } else {
                session.queue.addLast(observation);
            }
        }
    }

    public static synchronized long dropped() {
        return session == null ? 0L : session.dropped;
    }

    public static synchronized List<Observation> drain() {
        if (session == null) {
            return List.of();
        } else {
            List<Observation> observations = List.copyOf(session.queue);
            session.queue.clear();
            return observations;
        }
    }

    public static synchronized void start(SocketAddress socketAddress) {
        session = socketAddress == null ? null : new Session(socketAddress);
    }

    public static synchronized void stop() {
        session = null;
    }

    public record Observation(String source, String channel, Set<String> names, int bytes, long time) {
    }

    static final class Session {

        final Deque<Observation> queue = new ArrayDeque<>();

        long dropped;

        final SocketAddress remote;

        Session(SocketAddress remote) {
            this.remote = remote;
        }
    }
}
