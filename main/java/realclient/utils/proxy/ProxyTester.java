package realclient.utils.proxy;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.EOFException;
import java.net.ConnectException;
import java.net.InetSocketAddress;
import java.net.InetAddress;
import java.net.Inet4Address;
import java.net.NoRouteToHostException;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import net.minecraft.SharedConstants;

public final class ProxyTester {
    public static final String SUCCESS_PREFIX = "Proxy connection is working";
    private static final String TEST_HOST = "play.funtime.su";
    private static final int TEST_PORT = 25565;
    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "RealClient Proxy Test");
        thread.setDaemon(true);
        return thread;
    });

    private ProxyTester() {
    }

    public static CompletableFuture<String> test(ProxyProfile profile) {
        return CompletableFuture.supplyAsync(() -> {
            if (profile == null) return "Enter a valid IP:port first";
            String validationError = profile.validationError();
            if (validationError != null) return validationError;
            long started = System.nanoTime();
            try {
                if (profile.type == ProxyProfile.Type.SOCKS4) testSocks4(profile);
                else testSocks5(profile);
                long elapsedMillis = (System.nanoTime() - started) / 1_000_000L;
                return SUCCESS_PREFIX + " (" + elapsedMillis + " ms)";
            } catch (Exception error) {
                return describeFailure(error);
            }
        }, EXECUTOR);
    }

    private static Socket open(ProxyProfile profile) throws Exception {
        Socket socket = new Socket();
        try {
            InetSocketAddress address = profile.resolveAddress();
            socket.connect(address, 5000);
            socket.setSoTimeout(7000);
            socket.setTcpNoDelay(true);
            return socket;
        } catch (Exception error) {
            try { socket.close(); } catch (Exception ignored) {}
            throw error;
        }
    }

    private static void testSocks4(ProxyProfile profile) throws Exception {
        try (Socket socket = open(profile);
             DataInputStream in = new DataInputStream(socket.getInputStream());
             DataOutputStream out = new DataOutputStream(socket.getOutputStream())) {
            out.writeByte(4); out.writeByte(1); out.writeShort(TEST_PORT);
            byte[] target = resolveIpv4(TEST_HOST);
            if (target != null) out.write(target);
            else out.write(new byte[]{0, 0, 0, 1});
            writeZeroString(out, profile.username);
            if (target == null) writeZeroString(out, TEST_HOST);
            out.flush();
            int version = in.readUnsignedByte();
            int result = in.readUnsignedByte();
            in.readUnsignedShort(); in.readInt();
            if (version != 0 || result != 90) {
                throw new IllegalStateException("SOCKS4 rejected the request: " + socks4Result(result));
            }
            verifyMinecraftStatus(in, out);
        }
    }

    private static void testSocks5(ProxyProfile profile) throws Exception {
        try (Socket socket = open(profile);
             DataInputStream in = new DataInputStream(socket.getInputStream());
             DataOutputStream out = new DataOutputStream(socket.getOutputStream())) {
            boolean auth = (profile.username != null && !profile.username.isEmpty())
                    || (profile.password != null && !profile.password.isEmpty());
            out.writeByte(5); out.writeByte(auth ? 2 : 1); out.writeByte(0); if (auth) out.writeByte(2); out.flush();
            if (in.readUnsignedByte() != 5) throw new IllegalStateException("Not a SOCKS5 proxy");
            int method = in.readUnsignedByte();
            if (method == 255) throw new IllegalStateException("SOCKS5 authentication was rejected");
            if (method == 2) {
                byte[] user = profile.username.getBytes(StandardCharsets.UTF_8);
                byte[] pass = (profile.password == null ? "" : profile.password).getBytes(StandardCharsets.UTF_8);
                if (user.length > 255 || pass.length > 255) throw new IllegalStateException("Credentials are too long");
                out.writeByte(1); out.writeByte(user.length); out.write(user); out.writeByte(pass.length); out.write(pass); out.flush();
                if (in.readUnsignedByte() != 1 || in.readUnsignedByte() != 0) throw new IllegalStateException("SOCKS5 login was rejected");
            } else if (method != 0) {
                throw new IllegalStateException("Unsupported SOCKS5 authentication method");
            }
            byte[] host = TEST_HOST.getBytes(StandardCharsets.US_ASCII);
            out.writeByte(5); out.writeByte(1); out.writeByte(0); out.writeByte(3); out.writeByte(host.length); out.write(host); out.writeShort(TEST_PORT); out.flush();
            if (in.readUnsignedByte() != 5) throw new IllegalStateException("Invalid SOCKS5 response");
            int result = in.readUnsignedByte();
            in.readUnsignedByte();
            int addressType = in.readUnsignedByte();
            int length = switch (addressType) {
                case 1 -> 4;
                case 3 -> in.readUnsignedByte();
                case 4 -> 16;
                default -> throw new IllegalStateException("Invalid SOCKS5 address type");
            };
            byte[] boundAddress = in.readNBytes(length);
            if (boundAddress.length != length) throw new EOFException("Incomplete SOCKS5 response");
            in.readUnsignedShort();
            if (result != 0) {
                throw new IllegalStateException("SOCKS5 rejected the request: " + socks5Result(result));
            }
            verifyMinecraftStatus(in, out);
        }
    }

    public static boolean isSuccess(String result) {
        return result != null && result.startsWith(SUCCESS_PREFIX);
    }

    private static byte[] resolveIpv4(String host) throws UnknownHostException {
        for (InetAddress address : InetAddress.getAllByName(host)) {
            if (address instanceof Inet4Address) return address.getAddress();
        }
        return null;
    }

    private static String describeFailure(Exception error) {
        Throwable cause = error;
        while (cause.getCause() != null && cause.getCause() != cause) cause = cause.getCause();
        if (cause instanceof UnknownHostException) return "Proxy host was not found";
        if (cause instanceof SocketTimeoutException) return "Connection timed out";
        if (cause instanceof ConnectException) return "Proxy refused the connection";
        if (cause instanceof NoRouteToHostException) return "Proxy host is unreachable";
        if (cause instanceof EOFException) return "Proxy closed the connection";
        String message = cause.getMessage();
        return "Connection failed" + (message == null || message.isBlank() ? "" : ": " + message);
    }

    private static String socks4Result(int code) {
        return switch (code) {
            case 91 -> "request rejected";
            case 92 -> "ident service is unavailable";
            case 93 -> "user ID was rejected";
            default -> "code " + code;
        };
    }

    private static String socks5Result(int code) {
        return switch (code) {
            case 1 -> "general failure";
            case 2 -> "connection is not allowed";
            case 3 -> "network is unreachable";
            case 4 -> "host is unreachable";
            case 5 -> "connection refused";
            case 6 -> "TTL expired";
            case 7 -> "command is not supported";
            case 8 -> "address type is not supported";
            default -> "code " + code;
        };
    }

    private static void writeZeroString(DataOutputStream out, String value) throws Exception {
        if (value != null && !value.isEmpty()) out.write(value.getBytes(StandardCharsets.US_ASCII));
        out.writeByte(0);
    }

    private static void verifyMinecraftStatus(DataInputStream in, DataOutputStream out) throws Exception {
        ByteArrayOutputStream handshake = new ByteArrayOutputStream();
        writeVarInt(handshake, 0);
        writeVarInt(handshake, SharedConstants.getGameVersion().protocolVersion());
        writeString(handshake, TEST_HOST);
        handshake.write((TEST_PORT >>> 8) & 0xFF); handshake.write(TEST_PORT & 0xFF);
        writeVarInt(handshake, 1);
        writeFrame(out, handshake.toByteArray());
        writeFrame(out, new byte[]{0});
        out.flush();

        int frameLength = readVarInt(in);
        if (frameLength < 2 || frameLength > 1_048_576) throw new IllegalStateException("Invalid Minecraft status response");
        byte[] frame = in.readNBytes(frameLength);
        if (frame.length != frameLength) throw new IllegalStateException("Minecraft server closed the status request");
        DataInputStream response = new DataInputStream(new java.io.ByteArrayInputStream(frame));
        if (readVarInt(response) != 0) throw new IllegalStateException("Unexpected Minecraft status packet");
        int jsonLength = readVarInt(response);
        if (jsonLength <= 0 || jsonLength > response.available()) throw new IllegalStateException("Invalid Minecraft status JSON");
        String json = new String(response.readNBytes(jsonLength), StandardCharsets.UTF_8);
        if (!json.startsWith("{")) throw new IllegalStateException("Minecraft status response is invalid");
    }

    private static void writeFrame(DataOutputStream out, byte[] packet) throws Exception {
        writeVarInt(out, packet.length);
        out.write(packet);
    }

    private static void writeString(ByteArrayOutputStream out, String value) throws Exception {
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        writeVarInt(out, bytes.length);
        out.write(bytes);
    }

    private static void writeVarInt(java.io.OutputStream out, int value) throws Exception {
        while ((value & ~0x7F) != 0) {
            out.write((value & 0x7F) | 0x80);
            value >>>= 7;
        }
        out.write(value);
    }

    private static int readVarInt(DataInputStream in) throws Exception {
        int value = 0, position = 0;
        while (true) {
            int read = in.readUnsignedByte();
            value |= (read & 0x7F) << position;
            if ((read & 0x80) == 0) return value;
            position += 7;
            if (position > 28) throw new IllegalStateException("VarInt is too large");
        }
    }
}
