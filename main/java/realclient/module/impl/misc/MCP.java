package realclient.module.impl.misc;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executors;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.text.Text;
import realclient.event.EventInit;
import realclient.event.impl.EventPacket;
import realclient.event.impl.EventUpdate;
import realclient.event.player.EventInput;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.utils.notifications.Notifications;

/**
 * MCP port. Deviation: the Dimasik ScriptMcpDisabledBridge (63 KB script bridge)
 * is not present in RealClient, so this is a minimal JDK HttpServer JSON-RPC
 * backend on 0.0.0.0:3000/mcp exposing ping / getState / sendChat tools, plus
 * packet/input capture hooks mirroring the source listeners (priority -1000000
 * semantics kept by handling every EventPacket/EventInput while enabled).
 */
@IModule(name = "MCP", description = "Подключение ии к клиенту по 0.0.0.0:3000/mcp", category = Category.MISC, bind = -1)
@Environment(EnvType.CLIENT)
public final class MCP extends Module {
    private HttpServer server;
    private volatile boolean valid;
    private volatile long packetsSeen;
    private volatile long inputsSeen;

    public MCP() {
    }

    public boolean isValid() {
        return this.server != null && this.valid;
    }

    private void startServer() {
        try {
            HttpServer http = HttpServer.create(new InetSocketAddress("0.0.0.0", 3000), 0);
            http.createContext("/mcp", exchange -> {
                String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
                String response = handleRpc(body);
                byte[] bytes = response.getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
                exchange.sendResponseHeaders(200, bytes.length);
                try (OutputStream out = exchange.getResponseBody()) {
                    out.write(bytes);
                }
            });
            http.setExecutor(Executors.newCachedThreadPool(runnable -> {
                Thread thread = new Thread(runnable, "dimasik-mcp");
                thread.setDaemon(true);
                return thread;
            }));
            http.start();
            this.server = http;
            this.valid = true;
        } catch (IOException ex) {
            this.valid = false;
            Notifications.add("Не удалось открыть 0.0.0.0:3000/mcp: " + ex.getMessage());
        }
    }

    private void stopServer() {
        if (this.server != null) {
            this.server.stop(0);
            this.server = null;
        }
        this.valid = false;
    }

    private String handleRpc(String body) {
        String method = extractString(body, "\"method\"");
        if (method == null) method = "";
        return switch (method) {
            case "ping" -> "{\"jsonrpc\":\"2.0\",\"result\":{\"pong\":true}}";
            case "tools/list" -> "{\"jsonrpc\":\"2.0\",\"result\":{\"tools\":[\"ping\",\"getState\",\"sendChat\"]}}";
            case "getState" -> "{\"jsonrpc\":\"2.0\",\"result\":" + stateJson() + "}";
            case "sendChat" -> {
                String message = extractString(body, "\"message\"");
                if (message != null && !message.isBlank() && mc.player != null && mc.getNetworkHandler() != null) {
                    if (message.startsWith("/")) mc.getNetworkHandler().sendChatCommand(message.substring(1));
                    else mc.getNetworkHandler().sendChatMessage(message);
                    yield "{\"jsonrpc\":\"2.0\",\"result\":{\"sent\":true}}";
                }
                yield "{\"jsonrpc\":\"2.0\",\"result\":{\"sent\":false}}";
            }
            default -> "{\"jsonrpc\":\"2.0\",\"result\":{\"method\":\"" + escape(method) + "\",\"state\":" + stateJson() + "}}";
        };
    }

    private String stateJson() {
        boolean inWorld = mc.player != null && mc.world != null;
        String player = mc.player == null ? "null" : "\"" + escape(mc.player.getName().getString()) + "\"";
        String pos = inWorld
            ? mc.player.getX() + "," + mc.player.getY() + "," + mc.player.getZ()
            : "0,0,0";
        return "{\"player\":" + player + ",\"inWorld\":" + inWorld + ",\"pos\":\"" + pos + "\""
            + ",\"packets\":" + this.packetsSeen + ",\"inputs\":" + this.inputsSeen + "}";
    }

    private static String extractString(String body, String key) {
        int index = body.indexOf(key);
        if (index < 0) return null;
        int colon = body.indexOf(':', index + key.length());
        if (colon < 0) return null;
        int start = body.indexOf('"', colon);
        if (start < 0) return null;
        StringBuilder out = new StringBuilder();
        for (int i = start + 1; i < body.length(); i++) {
            char c = body.charAt(i);
            if (c == '\\' && i + 1 < body.length()) {
                out.append(body.charAt(++i));
            } else if (c == '"') {
                return out.toString();
            } else out.append(c);
        }
        return out.toString();
    }

    private static String escape(String text) {
        return text.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    @EventInit
    public void onPacket(EventPacket event) {
        this.packetsSeen++;
    }

    @EventInit
    public void onInput(EventInput event) {
        this.inputsSeen++;
    }

    @EventInit
    public void onTick(EventUpdate event) {
        // Mirrors source START_CLIENT_TICK bridge.calculate() hook.
        if (this.server == null) startServer();
    }

    @Override
    public void onEnable() {
        super.onEnable();
        startServer();
    }

    @Override
    public void onDisable() {
        stopServer();
        super.onDisable();
    }

    public List<String> recentChat() {
        ArrayList<String> list = new ArrayList<>();
        if (mc.inGameHud != null) {
            for (Text line : List.<Text>of()) list.add(line.getString());
        }
        return list;
    }
}
