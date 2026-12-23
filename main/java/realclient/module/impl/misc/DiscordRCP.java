package realclient.module.impl.misc;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen;
import net.minecraft.client.gui.screen.world.SelectWorldScreen;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.com.discord.DiscordEventHandlers;
import realclient.com.discord.DiscordNativeLoader;
import realclient.com.discord.DiscordRPC;
import realclient.com.discord.DiscordRichPresence;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.utils.telemetry.LaunchNotificationClient;

@IModule(
    name = "DiscordRPC",
    description = "Активность в дискорде",
    category = Category.MISC,
    bind = -1
)
@Environment(EnvType.CLIENT)
public class DiscordRCP extends Module {
    private static volatile String currentUserId = "";
    private static volatile String currentAvatarHash = "";
    private static volatile String currentUsername = "";

    public static String getCurrentUserId() { return currentUserId; }
    public static String getCurrentAvatarHash() { return currentAvatarHash; }
    public static String getCurrentUsername() { return currentUsername; }

    private DiscordRPC rpc;
    private DiscordEventHandlers handlers;
    private final DiscordRichPresence presence = new DiscordRichPresence();
    private volatile boolean started = false;
    private volatile boolean ready = false;
    private volatile boolean shutdown = false;
    private Thread thread;
    private volatile ClientState currentState;
    private volatile long stateChangedAt;
    private final BooleanSetting launchNotifications = new BooleanSetting(
        "Телеметрия запуска (Discord/ОС)", false);

    private static final String LARGE_IMAGE_URL = "https://upload.wikimedia.org/wikipedia/commons/2/2c/Rotating_earth_%28large%29.gif"; // animated GIF (the old GitHub URL is dead - 404)
    private static final String LARGE_IMAGE_TOOLTIP = "RealClient?";
    private static final String SMALL_IMAGE_URL = "https://i.pinimg.com/736x/de/b7/20/deb72064841b7e8e29d8737cd3133dbd.jpg";
    private static final String SMALL_IMAGE_TOOLTIP = "rw is cooked";

    public DiscordRCP() {
        this.currentState = ClientState.LOADING;
        this.stateChangedAt = System.currentTimeMillis() / 1000L;
        this.addSettings(this.launchNotifications);
        this.enable = false;
        this.defaultEnabled = false;
        Thread initThread = new Thread(() -> {
            try {
                Thread.sleep(1500L);
            } catch (InterruptedException ignored) {}
            if (this.enable) {
                this.startRpc();
            }
        }, "TH-RPC-Init");
        initThread.setDaemon(true);
        initThread.start();
        Runtime.getRuntime().addShutdownHook(new Thread(this::onShutdownEvent, "TH-RPC-Shutdown"));
    }

    @Override
    public void onEnable() {
        super.onEnable();
        this.startRpc();
    }

    public synchronized void startRpc() {
        if (!DiscordNativeLoader.isEnabled()) return;
        if (this.started) {
            return;
        }
        try {
            DiscordNativeLoader.ensureLoaded();
            this.rpc = DiscordRPC.INSTANCE;
        } catch (Throwable t) {
            this.started = false;
            System.out.println("[DiscordRPC] не удалось загрузить нативную библиотеку Discord RPC: " + t.getClass().getSimpleName() + " " + (t.getMessage() == null ? "" : t.getMessage()));
            t.printStackTrace();
            return;
        }
        this.started = true;
        this.handlers = new DiscordEventHandlers.Builder()
            .ready(user -> {
                this.ready = true;
                currentUserId = user == null || user.userId == null ? "" : user.userId;
                currentAvatarHash = user == null || user.avatar == null ? "" : user.avatar;
                currentUsername = user == null || user.username == null ? "" : user.username;

                System.out.println("[DiscordRPC] Ready user=" + (user == null ? "null" : user.username + "#" + user.discriminator));
                this.updatePresence();
                this.rpc.Discord_UpdatePresence(this.presence);
            })
            .errored((code, message) -> System.out.println("[DiscordRPC] Error code=" + code + " message=" + message))
            .disconnected((code, message) -> {
                this.ready = false;
                currentUserId = "";
                currentAvatarHash = "";
                currentUsername = "";
                System.out.println("[DiscordRPC] Disconnected code=" + code + " message=" + message);
            })
            .build();
        this.rpc.Discord_Initialize("1492424863204507748", this.handlers, true, "");
        this.presence.startTimestamp = System.currentTimeMillis() / 1000L;
        this.thread = new Thread(() -> {
            try {
                while (!Thread.currentThread().isInterrupted() && !this.shutdown) {
                    this.rpc.Discord_RunCallbacks();
                    ClientState newState = this.detectState();
                    if (newState != this.currentState) {
                        this.currentState = newState;
                        this.stateChangedAt = System.currentTimeMillis() / 1000L;
                    }
                    if (this.ready) {
                        this.updatePresence();
                        this.rpc.Discord_UpdatePresence(this.presence);
                    }
                    Thread.sleep(3000L);
                }
            } catch (InterruptedException ignored) {}
        }, "TH-RPC-Handler");
        this.thread.setDaemon(true);
        this.thread.start();
    }

    public void scheduleLaunchNotification() {
        if (LaunchNotificationClient.isConfigured()) {
            this.launchNotifications.set(true);
        }

    }

    private ClientState detectState() {
        try {
            if (mc.player != null && mc.world != null) {
                return mc.getCurrentServerEntry() != null ? ClientState.IN_GAME : ClientState.SINGLEPLAYER;
            }
            var screen = mc.currentScreen;
            if (screen == null) {
                return ClientState.LOADING;
            }
            if (screen instanceof TitleScreen) {
                return ClientState.MAIN_MENU;
            }
            if (screen instanceof MultiplayerScreen) {
                return ClientState.MULTIPLAYER_MENU;
            }
            if (screen instanceof SelectWorldScreen) {
                return ClientState.SINGLEPLAYER;
            }
            return ClientState.MAIN_MENU;
        } catch (Exception ignored) {
            return ClientState.LOADING;
        }
    }

    private void updatePresence() {
        ClientState state = this.currentState;
        this.presence.startTimestamp = this.stateChangedAt;
        this.presence.largeImageKey = LARGE_IMAGE_URL;
        this.presence.largeImageText = LARGE_IMAGE_TOOLTIP;
        this.presence.smallImageKey = SMALL_IMAGE_URL.isEmpty() ? null : SMALL_IMAGE_URL;
        this.presence.smallImageText = SMALL_IMAGE_URL.isEmpty() ? null : SMALL_IMAGE_TOOLTIP;
        this.presence.button_label_1 = "owner";
        this.presence.button_url_1 = "https://yanderov.lol";
        this.presence.button_label_2 = null;
        this.presence.button_url_2 = null;
        switch (state) {
            case LOADING -> this.presence.details = "Загрузка клиента...";
            case MAIN_MENU -> this.presence.details = "Главное меню";
            case MULTIPLAYER_MENU -> this.presence.details = "Выбирает сервер";
            case SINGLEPLAYER -> this.presence.details = "Одиночная игра";
            case IN_GAME -> {
                String serverIp = this.getServerIp();
                this.presence.details = serverIp.isEmpty() ? "Уже в сети" : serverIp;
            }
        }
        this.presence.state = "Сессия: " + this.getPlayerName();
    }

    private String getPlayerName() {
        try {
            if (NameProtect.isEnabled()) {
                String name = NameProtect.fakeName;
                if (name != null && !name.isEmpty()) {
                    return name;
                }
            }
            if (mc.player != null) {
                return mc.player.getName().getString();
            }
            if (mc.getSession() != null) {
                return mc.getSession().getUsername();
            }
        } catch (Exception ignored) {}
        return "...";
    }

    private String getServerIp() {
        try {
            var entry = mc.getCurrentServerEntry();
            if (entry != null && entry.address != null) {
                return entry.address;
            }
        } catch (Exception ignored) {}
        return "";
    }

    @Override
    public void onDisable() {
        this.started = false;
        this.ready = false;
        if (this.thread != null && this.thread.isAlive()) {
            this.thread.interrupt();
        }
        if (this.rpc != null) {
            this.rpc.Discord_ClearPresence();
            this.rpc.Discord_Shutdown();
        }
        super.onDisable();
    }

    public void onShutdownEvent() {
        this.shutdown = true;
        Thread t = this.thread;
        if (t != null && t.isAlive()) {
            t.interrupt();
            try {
                t.join(500L);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
        }
        try {
            if (this.rpc != null) {
                this.rpc.Discord_ClearPresence();
                this.rpc.Discord_Shutdown();
            }
        } catch (Throwable ignored) {}
        this.started = false;
        this.ready = false;
    }

    public static enum ClientState {
        LOADING,
        MAIN_MENU,
        SINGLEPLAYER,
        MULTIPLAYER_MENU,
        IN_GAME;
    }
}
