package realclient.testbridge;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.File;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.util.ScreenshotRecorder;
import realclient.RealClient;
import realclient.module.api.Module;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.module.api.setting.impl.ModeSetting;
import realclient.module.api.setting.impl.SliderSetting;
import realclient.utils.commands.CommandManager;

/**
 * DEV-ONLY in-game test bridge for the MCP server in oi/mcp-server.
 * Starts only when the system property {@code realclient.testbridge} is set
 * (value = port, or "true" for 28765). Binds 127.0.0.1 only. All Minecraft-touching
 * work is marshalled onto the client thread. Never active in normal launches.
 */
public final class TestBridgeServer {
    private static final int DEFAULT_PORT = 28765;
    private static boolean started;

    private TestBridgeServer() {
    }

    public static synchronized void startIfEnabled() {
        String prop = System.getProperty("realclient.testbridge");
        if (prop == null || prop.isBlank() || started) return;
        int port = DEFAULT_PORT;
        try {
            port = Integer.parseInt(prop.trim());
        } catch (NumberFormatException ignored) {
        }
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", port), 0);
            server.createContext("/ping", ex -> respond(ex, 200, "ok"));
            server.createContext("/modules", ex -> respond(ex, 200, onClient(TestBridgeServer::modulesText)));
            server.createContext("/toggle", ex -> respond(ex, 200, onClient(() -> toggle(params(ex)))));
            server.createContext("/setting", ex -> respond(ex, 200, onClient(() -> setting(params(ex)))));
            server.createContext("/command", ex -> respond(ex, 200, onClient(() -> command(params(ex)))));
            server.createContext("/commands", ex -> respond(ex, 200, onClient(TestBridgeServer::commandsText)));
            server.createContext("/state", ex -> respond(ex, 200, onClient(TestBridgeServer::stateText)));
            server.createContext("/screenshot", ex -> respond(ex, 200, onClient(() -> screenshot(params(ex)))));
            server.createContext("/giveitem", ex -> respond(ex, 200, onClient(() -> giveItem(params(ex)))));
            server.setExecutor(Executors.newCachedThreadPool(r -> {
                Thread t = new Thread(r, "realclient-testbridge");
                t.setDaemon(true);
                return t;
            }));
            server.start();
            started = true;
            System.out.println("[TestBridge] listening on 127.0.0.1:" + port);
        } catch (Throwable error) {
            System.err.println("[TestBridge] failed to start: " + error);
        }
    }

    private static String modulesText() {
        if (RealClient.get == null || RealClient.get.manager == null) return "error: not initialized";
        StringBuilder sb = new StringBuilder();
        for (Module module : RealClient.get.manager.module) {
            sb.append(module.name).append('|').append(module.enable).append('|')
                    .append(module.category).append('\n');
        }
        return sb.toString();
    }

    private static String toggle(Map<String, String> p) {
        Module module = findModule(p.getOrDefault("name", ""));
        if (module == null) return "error: module not found: " + p.get("name");
        boolean on = !"false".equalsIgnoreCase(p.getOrDefault("on", "true"));
        module.setState(on);
        return "ok " + module.name + " enabled=" + module.enable;
    }

    private static String setting(Map<String, String> p) {
        Module module = findModule(p.getOrDefault("module", ""));
        if (module == null) return "error: module not found: " + p.get("module");
        String settingName = p.getOrDefault("setting", "");
        String value = p.getOrDefault("value", "");
        for (var setting : module.getSettings()) {
            if (!setting.name.equalsIgnoreCase(settingName)) continue;
            if (setting instanceof BooleanSetting bs) {
                bs.set(Boolean.parseBoolean(value));
                return "ok " + module.name + "." + settingName + "=" + bs.get();
            }
            if (setting instanceof SliderSetting ss) {
                ss.current = Double.parseDouble(value);
                return "ok " + module.name + "." + settingName + "=" + ss.current;
            }
            if (setting instanceof ModeSetting ms) {
                for (int i = 0; i < ms.modes.size(); i++) {
                    if (ms.modes.get(i).equalsIgnoreCase(value)) {
                        ms.currentMode = ms.modes.get(i);
                        ms.index = i;
                        return "ok " + module.name + "." + settingName + "=" + ms.currentMode;
                    }
                }
                return "error: unknown mode '" + value + "' (have " + ms.modes + ")";
            }
            return "error: unsupported setting type " + setting.getClass().getSimpleName();
        }
        return "error: setting not found: " + settingName + " on " + module.name;
    }

    private static String command(Map<String, String> p) {
        String text = p.getOrDefault("text", "");
        boolean handled = CommandManager.getInstance().handleMessage(text);
        return "handled=" + handled;
    }

    private static String commandsText() {
        StringBuilder sb = new StringBuilder();
        for (CommandManager.RegisteredCommand reg : CommandManager.getInstance().getRegisteredCommands()) {
            sb.append(reg.command().name()).append('|')
                    .append(String.join(",", reg.aliases())).append('\n');
        }
        return sb.toString();
    }

    private static String stateText() {
        MinecraftClient mc = MinecraftClient.getInstance();
        String screen = mc.currentScreen == null ? "none" : mc.currentScreen.getClass().getSimpleName();
        String player = mc.player == null ? "none"
                : mc.player.getX() + "," + mc.player.getY() + "," + mc.player.getZ();
        return "screen=" + screen + " player=" + player + " world=" + (mc.world != null);
    }

    private static String screenshot(Map<String, String> p) throws Exception {
        MinecraftClient mc = MinecraftClient.getInstance();
        String name = p.getOrDefault("name", "shot").replaceAll("[^A-Za-z0-9_.-]", "_");
        if (name.isBlank()) name = "shot";
        File dir = new File(mc.runDirectory, "mcp-shots");
        // ScreenshotRecorder treats the argument as a directory and writes
        // <dir>/screenshots/<timestamp>.png inside it (passing a .png file failed).
        File shotsDir = new File(dir, "screenshots");
        shotsDir.mkdirs();
        long before = shotsDir.listFiles() == null ? 0 : shotsDir.listFiles().length;
        ScreenshotRecorder.saveScreenshot(dir, mc.getFramebuffer(), text -> {
        });
        Thread.sleep(800);
        File[] files = shotsDir.listFiles((d, n) -> n.endsWith(".png"));
        if (files == null || files.length == 0) return "missing " + shotsDir.getAbsolutePath();
        java.util.Arrays.sort(files, java.util.Comparator.comparingLong(File::lastModified));
        File newest = files[files.length - 1];
        File target = new File(dir, name.endsWith(".png") ? name : name + ".png");
        try {
            java.nio.file.Files.copy(newest.toPath(), target.toPath(),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        } catch (Exception ignored) {
            target = newest;
        }
        long after = shotsDir.listFiles() == null ? before : shotsDir.listFiles().length;
        return (after >= before ? "saved " : "missing ") + target.getAbsolutePath();
    }

    /** Dev-only: put an item into the selected hotbar slot (e.g. item=chorus_fruit). */
    private static String giveItem(Map<String, String> p) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null) return "error: no player (not in world)";
        String id = p.getOrDefault("item", "chorus_fruit");
        net.minecraft.item.Item item = net.minecraft.registry.Registries.ITEM.get(
                net.minecraft.util.Identifier.ofVanilla(id.replace("minecraft:", "")));
        if (item == null || item == net.minecraft.item.Items.AIR) return "error: unknown item " + id;
        int count = 1;
        try {
            count = Math.max(1, Math.min(64, Integer.parseInt(p.getOrDefault("count", "1"))));
        } catch (NumberFormatException ignored) {
        }
        mc.player.getInventory().setStack(mc.player.getInventory().getSelectedSlot(), new net.minecraft.item.ItemStack(item, count));
        return "ok gave " + id + " x" + count;
    }

    private static Module findModule(String name) {
        if (RealClient.get == null || RealClient.get.manager == null || name == null) return null;
        for (Module module : RealClient.get.manager.module) {
            if (module.name.equalsIgnoreCase(name)) return module;
        }
        return null;
    }

    private static Map<String, String> params(HttpExchange ex) {
        Map<String, String> map = new HashMap<>();
        String query = ex.getRequestURI().getRawQuery();
        if (query == null) return map;
        for (String pair : query.split("&")) {
            int eq = pair.indexOf('=');
            if (eq > 0) {
                map.put(URLDecoder.decode(pair.substring(0, eq), StandardCharsets.UTF_8),
                        URLDecoder.decode(pair.substring(eq + 1), StandardCharsets.UTF_8));
            }
        }
        return map;
    }

    private static String onClient(Callable<String> task) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null) return "error: no client";
        AtomicReference<String> result = new AtomicReference<>();
        AtomicReference<Throwable> failure = new AtomicReference<>();
        CountDownLatch latch = new CountDownLatch(1);
        mc.execute(() -> {
            try {
                result.set(task.call());
            } catch (Throwable error) {
                failure.set(error);
            } finally {
                latch.countDown();
            }
        });
        try {
            if (!latch.await(20, TimeUnit.SECONDS)) return "error: client thread timeout";
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            return "error: interrupted";
        }
        Throwable error = failure.get();
        if (error != null) {
            return "error: " + error.getClass().getSimpleName() + ": " + error.getMessage();
        }
        String value = result.get();
        return value == null ? "" : value;
    }

    private static void respond(HttpExchange ex, int status, String body) {
        try {
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            ex.getResponseHeaders().set("Content-Type", "text/plain; charset=utf-8");
            ex.sendResponseHeaders(status, bytes.length);
            try (OutputStream out = ex.getResponseBody()) {
                out.write(bytes);
            }
        } catch (Exception ignored) {
        } finally {
            ex.close();
        }
    }
}
