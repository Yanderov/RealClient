package realclient.utils.proxy;

import io.netty.handler.proxy.ProxyHandler;
import io.netty.handler.proxy.Socks4ProxyHandler;
import io.netty.handler.proxy.Socks5ProxyHandler;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;

public final class ProxyProfile {
    public static final long CONNECT_TIMEOUT_MILLIS = 10_000L;

    public enum Type { SOCKS4, SOCKS5 }

    public record Endpoint(String host, int port) {
    }

    public String endpoint = "";
    public Type type = Type.SOCKS5;
    public String username = "";
    public String password = "";

    public ProxyProfile() {
    }

    public ProxyProfile(String endpoint, Type type, String username, String password) {
        this.endpoint = endpoint == null ? "" : endpoint.trim();
        this.type = type == null ? Type.SOCKS5 : type;
        this.username = username == null ? "" : username;
        this.password = password == null ? "" : password;
    }

    public Endpoint parsedEndpoint() {
        String value = endpoint == null ? "" : endpoint.trim();
        String host;
        String portText;
        if (value.startsWith("[")) {
            int end = value.indexOf(']');
            if (end <= 1 || end + 1 >= value.length() || value.charAt(end + 1) != ':') return null;
            host = value.substring(1, end);
            portText = value.substring(end + 2);
        } else {
            int split = value.lastIndexOf(':');
            if (split <= 0 || split == value.length() - 1) return null;
            host = value.substring(0, split).trim();
            portText = value.substring(split + 1).trim();
        }
        try {
            int port = Integer.parseInt(portText);
            return host.isEmpty() || port < 1 || port > 65535 ? null : new Endpoint(host, port);
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    public InetSocketAddress resolveAddress() throws UnknownHostException {
        Endpoint parsed = parsedEndpoint();
        if (parsed == null) throw new UnknownHostException("Invalid proxy address");

        InetAddress[] addresses = InetAddress.getAllByName(parsed.host());
        if (addresses.length == 0) throw new UnknownHostException(parsed.host());

        InetAddress selected = addresses[0];
        for (InetAddress candidate : addresses) {
            if (candidate instanceof Inet4Address) {
                selected = candidate;
                break;
            }
        }
        return new InetSocketAddress(selected, parsed.port());
    }

    public String validationError() {
        if (parsedEndpoint() == null) return "Invalid proxy IP:port";
        String user = username == null ? "" : username;
        String pass = password == null ? "" : password;
        if (user.indexOf('\0') >= 0 || pass.indexOf('\0') >= 0) {
            return "Credentials contain an invalid character";
        }
        if (type == Type.SOCKS4) {
            for (int i = 0; i < user.length(); i++) {
                if (user.charAt(i) > 0x7F) return "SOCKS4 user ID must use ASCII";
            }
            if (user.getBytes(StandardCharsets.US_ASCII).length > 255) return "SOCKS4 user ID is too long";
        } else {
            if (user.getBytes(StandardCharsets.UTF_8).length > 255) return "SOCKS5 username is too long";
            if (pass.getBytes(StandardCharsets.UTF_8).length > 255) return "SOCKS5 password is too long";
        }
        return null;
    }

    public boolean isValid() {
        return validationError() == null;
    }

    public ProxyHandler createHandler() throws UnknownHostException {
        if (!isValid()) return null;
        InetSocketAddress address = resolveAddress();
        String user = username == null ? "" : username;
        String pass = password == null ? "" : password;
        ProxyHandler handler = type == Type.SOCKS4
                ? new Socks4ProxyHandler(address, user.isEmpty() ? null : user)
                : new Socks5ProxyHandler(address, user.isEmpty() ? null : user, pass.isEmpty() ? null : pass);
        handler.setConnectTimeoutMillis(CONNECT_TIMEOUT_MILLIS);
        return handler;
    }
}
