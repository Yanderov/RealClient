package vesence.bots;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.world.LevelLoadingScreen;
import net.minecraft.client.input.Input;
import net.minecraft.client.input.KeyboardInput;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.DisconnectionInfo;
import net.minecraft.network.PacketApplyBatcher;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import vesence.Vesence;
import vesence.mixin.BotMinecraftAccessor;
import vesence.module.api.Module;
import vesence.utils.config.VesencePaths;

/** All sessions of the running game: the main account plus up to "Макс. ботов" bots. */
public final class BotManager {
    private static BotManager instance;
    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9_]{3,16}");
    private static final long RECONNECT_DELAY = 5000L;
    private static final long LOGIN_DELAY = 1200L;

    private final Map<String, BotSession> bots = new LinkedHashMap<>();
    private final BotSession main = new BotSession("main");
    private BotSession foreground;
    private final Map<String, Long> reconnects = new HashMap<>();
    private boolean ticking;
    private boolean applyingProfile;
    /** True only inside switchTo: autosave must not snapshot the half-switched state. */
    private boolean switching;
    private int maxBots = 5;
    private boolean relayChat;

    private BotManager() {
        this.main.setState(BotState.CONNECTED);
        load();
    }

    public static synchronized BotManager get() {
        if (instance == null) instance = new BotManager();
        return instance;
    }

    public static boolean validName(String name) {
        return name != null && NAME.matcher(name).matches();
    }

    /** Packets and events of this connection or listener belong to a session that is not on screen. */
    public boolean isBackground(BotSession session) {
        return session != null && !isForeground(session);
    }

    public boolean isForeground(BotSession session) {
        return view() == session;
    }

    public BotSession view() {
        return this.foreground != null ? this.foreground : this.main;
    }

    public BotSession main() {
        return this.main;
    }

    public Collection<BotSession> bots() {
        return Collections.unmodifiableCollection(this.bots.values());
    }

    public BotSession find(String name) {
        if (name == null) return null;
        BotSession direct = this.bots.get(name);
        if (direct != null) return direct;
        for (BotSession session : this.bots.values()) {
            if (session.name().equalsIgnoreCase(name)) return session;
        }
        return null;
    }

    public boolean add(String name, String ip, String password, boolean autoReconnect) {
        if (!validName(name) || ip == null || ip.isBlank()) return false;
        if (find(name) != null || this.bots.size() >= this.maxBots) return false;
        BotSession session = new BotSession(name);
        session.setIp(ip.trim());
        session.setPassword(password == null ? "" : password);
        session.setAutoReconnect(autoReconnect);
        this.bots.put(name, session);
        save();
        session.connect(session.ip());
        return true;
    }

    public boolean remove(String name) {
        if (BotContext.current() != null) {
            // Session objects are swapped into the client right now; delete after the tick.
            MinecraftClient.getInstance().send(() -> remove(name));
            return true;
        }
        BotSession session = find(name);
        if (session == null) return false;
        if (this.foreground == session) switchToMain();
        this.reconnects.remove(session.name());
        session.disconnect();
        this.bots.remove(session.name());
        save();
        return true;
    }

    public void reconnect(BotSession session) {
        if (session == null || session == this.main || session.ip() == null) return;
        this.reconnects.remove(session.name());
        if (session.state() == BotState.ERROR) session.setState(BotState.DISCONNECTED);
        session.connect(session.ip());
    }

    public void disconnect(BotSession session) {
        if (session == null || session == this.main) return;
        if (BotContext.current() != null) {
            MinecraftClient.getInstance().send(() -> disconnect(session));
            return;
        }
        if (this.foreground == session) switchToMain();
        this.reconnects.remove(session.name());
        session.disconnect();
    }

    public void update(BotSession session, String ip, String password, boolean autoReconnect) {
        if (session == null || session == this.main) return;
        if (ip != null && !ip.isBlank()) session.setIp(ip.trim());
        if (password != null) session.setPassword(password);
        session.setAutoReconnect(autoReconnect);
        if (!autoReconnect) this.reconnects.remove(session.name());
        save();
    }

    public void onLost(BotSession session) {
        if (session == this.main) {
            switchToMain();
            return;
        }
        if (session.state() == BotState.DISCONNECTED) return;
        if (this.foreground == session) switchToMain();
        ClientConnection connection = session.connection();
        if (session.error() == null && connection != null) {
            DisconnectionInfo info = connection.getDisconnectionInfo();
            if (info != null && info.reason() != null) session.setError(info.reason().getString());
        }
        if (session.error() == null) session.setError("Соединение закрыто");
        session.setState(BotState.DISCONNECTED);
        session.clear();
        boolean again = scheduleReconnect(session);
        notice("§cБот §f" + session.name() + " §cотключён: §7" + session.error() + (again ? "§7, переподключаюсь…" : ""));
    }

    void onConnectFailed(BotSession session) {
        if (!this.bots.containsValue(session)) return;
        session.clear();
        boolean again = scheduleReconnect(session);
        notice("§cБот §f" + session.name() + " §cне зашёл: §7" + session.error() + (again ? "§7, повтор через 5с" : ""));
    }

    private boolean scheduleReconnect(BotSession session) {
        if (!session.autoReconnect() || session.ip() == null || !this.bots.containsValue(session)) return false;
        this.reconnects.put(session.name(), System.currentTimeMillis() + RECONNECT_DELAY);
        return true;
    }

    private void runReconnects(long now) {
        Iterator<Map.Entry<String, Long>> iterator = this.reconnects.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<String, Long> entry = iterator.next();
            if (now < entry.getValue()) continue;
            iterator.remove();
            BotSession session = this.bots.get(entry.getKey());
            if (session != null && session.autoReconnect() && session.ip() != null
                    && !session.isConnected() && session.state() != BotState.CONNECTING) {
                session.setState(BotState.DISCONNECTED);
                session.connect(session.ip());
            }
        }
    }

    public long reconnectIn(BotSession session) {
        Long at = this.reconnects.get(session.name());
        return at == null ? -1L : Math.max(0L, at - System.currentTimeMillis());
    }

    public boolean switchToMain() {
        return switchTo(this.main);
    }

    /** Puts a session on screen: its world is rendered and the keyboard controls its player. */
    public boolean switchTo(BotSession session) {
        if (session == null) return false;
        if (session == view()) return true;
        if (session != this.main && !session.isInWorld()) return false;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (BotContext.current() != null) {
            mc.send(() -> switchTo(session));
            return true;
        }
        this.switching = true;
        try {
        BotSession previous = view();
        // The compass is a per-account marker: it must not follow another bot around.
        vesence.utils.gps.GpsController.stop();
        // Each session owns its module configuration: snapshot the one being left behind
        // before any of its modules are switched off, and persist it right away.
        captureProfile(previous);
        save();
        boolean restoreTarget = session.profile() != null;
        if (restoreTarget) {
            withModuleSoundsSuppressed(() -> disableAllModules());
        }
        if (previous == this.main) markMain();
        mc.getPacketApplyBatcher().apply();
        if (previous.batcher() != null) previous.batcher().apply();
        previous.setWorld(mc.world);
        previous.setPlayer(mc.player);
        previous.setInteraction(mc.interactionManager);
        previous.setScreen(null);
        if (mc.player != null) {
            previous.setHandler(mc.player.networkHandler);
            mc.player.input = new Input();
        }
        this.foreground = session == this.main ? null : session;
        show(session);
        if (restoreTarget) {
            withModuleSoundsSuppressed(() -> applyProfile(session));
        } else {
            // First visit: the account starts from what is on screen now, then diverges.
            session.setProfile(snapshotCurrent());
        }
        return true;
        } finally {
            this.switching = false;
        }
    }

    /** True when a bot (not the main account) is the session on screen. */
    public boolean hasNonMainForeground() {
        return this.foreground != null;
    }

    public static synchronized BotManager peek() {
        return instance;
    }

    /** Snapshot of every module's enabled state and settings, as a config file's "Features" object. */
    private JsonObject snapshotCurrent() {
        JsonObject profile = new JsonObject();
        if (Vesence.get == null || Vesence.get.manager == null) return profile;
        for (Module module : Vesence.get.manager.getModules()) {
            if (module instanceof vesence.module.impl.player.Bots) continue; // manager settings stay global
            try {
                profile.add(module.name, module.save());
            } catch (RuntimeException error) {
                System.err.println("[Bots] failed to save profile of " + module.name + ": " + error);
            }
        }
        // Full per-session config: HUD layout (positions, element states and their settings)
        // belongs to this session too, not to the shared global config file.
        try {
            JsonObject hudLayout = new JsonObject();
            for (Map.Entry<String, JsonObject> entry
                    : vesence.utils.cfg.DraggableManager.getInstance().snapshotElementStates().entrySet()) {
                hudLayout.add(entry.getKey(), entry.getValue());
            }
            profile.add("__hudLayout", hudLayout);
        } catch (Throwable error) {
            System.err.println("[Bots] failed to snapshot HUD layout: " + error);
        }
        return profile;
    }

    private void captureProfile(BotSession session) {
        if (session == null) return;
        session.setProfile(snapshotCurrent());
    }

    /** Runs one tick of a background bot with ITS profile applied, then restores the foreground. */
    public void tickWithProfile(BotSession session, Runnable tick) {
        if (session == null || session == view()) {
            tick.run();
            return;
        }
        JsonObject foregroundProfile = snapshotCurrent();
        boolean restore = session.profile() != null;
        if (restore) {
            withModuleSoundsSuppressed(() -> applyProfile(session));
        }
        try {
            tick.run();
        } finally {
            captureProfile(session);
            withModuleSoundsSuppressed(() -> applyProfileEntries(view(), foregroundProfile));
        }
    }

    /**
     * Resets a bot's own config to a fresh copy of the main account's config. Only that bot is
     * touched: the main profile and the on-screen state stay as they are. When the bot itself is
     * on screen the reset is applied immediately, so the GUI shows it and the next autosave
     * cannot resurrect the bot's old settings.
     */
    public void resetProfile(BotSession session) {
        if (session == null || session == this.main) return;
        JsonObject mainProfile = this.main.profile();
        if (mainProfile == null && view() == this.main) {
            mainProfile = snapshotCurrent();
        }
        if (mainProfile != null) {
            session.setProfile(mainProfile.deepCopy());
        } else if (view() == session) {
            // No main profile captured yet and the bot is on screen: reset to everything off.
            withModuleSoundsSuppressed(this::disableAllModules);
            session.setProfile(snapshotCurrent());
        } else {
            session.setProfile(null);
        }
        save();
        if (view() == session && session.profile() != null) {
            withModuleSoundsSuppressed(() -> applyProfileEntries(session, session.profile()));
        }
    }

    public boolean isApplyingProfile() {
        return this.applyingProfile;
    }

    public boolean isSwitching() {
        return this.switching;
    }

    /** Called from the autosave path: while a bot is on screen its config goes to its own profile. */
    public void captureForegroundProfile() {
        // The session is fixed at request time: a switch before the queued task runs
        // must not write the old state into the new profile.
        BotSession session = view();
        MinecraftClient mc = MinecraftClient.getInstance();
        if (!mc.isOnThread()) {
            mc.execute(() -> {
                captureProfile(session);
                save();
            });
            return;
        }
        captureProfile(session);
        save();
    }

    private static void withModuleSoundsSuppressed(Runnable action) {
        boolean previous = vesence.utils.render.utils.ClientSound.suppressModuleToggle;
        vesence.utils.render.utils.ClientSound.suppressModuleToggle = true;
        try {
            action.run();
        } finally {
            vesence.utils.render.utils.ClientSound.suppressModuleToggle = previous;
        }
    }

    private void disableAllModules() {
        if (Vesence.get == null || Vesence.get.manager == null) return;
        for (Module module : Vesence.get.manager.getModules()) {
            if (module instanceof vesence.module.impl.player.Bots) continue;
            if (!module.enable) continue;
            try {
                module.setState(false);
            } catch (RuntimeException error) {
                System.err.println("[Bots] failed to disable " + module.name + ": " + error);
            }
        }
    }

    private void applyProfile(BotSession session) {
        JsonObject profile = session.profile();
        if (profile == null || Vesence.get == null || Vesence.get.manager == null) return;
        this.applyingProfile = true;
        try {
            applyProfileEntries(session, profile);
        } finally {
            this.applyingProfile = false;
        }
    }

    private void applyProfileEntries(BotSession session, JsonObject profile) {
        for (Module module : Vesence.get.manager.getModules()) {
            if (module instanceof vesence.module.impl.player.Bots) continue;
            JsonElement saved = profile.get(module.name);
            if (saved == null || !saved.isJsonObject()) {
                // A profile saved by an older build has no entry for a new module.
                module.setState(module.defaultEnabled);
                continue;
            }
            try {
                module.load(saved.getAsJsonObject());
            } catch (RuntimeException error) {
                System.err.println("[Bots] failed to load profile of " + module.name + ": " + error);
            }
            // A profile is authoritative: save() only writes "enable" when the module was ON,
            // and load() leaves the state alone when it is absent. Without forcing it, a module
            // that is ON for the foreground session stayed ON during a background bot's tick,
            // and the capture right after the tick wrote that ON state into the bot's profile —
            // turning a module off for a bot never stuck.
            boolean enabled = saved.getAsJsonObject().has("enable")
                    && saved.getAsJsonObject().get("enable").getAsBoolean();
            if (module.enable != enabled) module.setState(enabled);
        }
        try {
            vesence.wonderful.runtime.WonderfulRuntime.getInstance().enforceConflictsNow();
        } catch (Throwable ignored) {
        }
        // Restore this session's HUD layout (positions + element settings).
        try {
            if (profile.has("__hudLayout") && profile.get("__hudLayout").isJsonObject()) {
                Map<String, JsonObject> states = new HashMap<>();
                for (Map.Entry<String, JsonElement> entry
                        : profile.getAsJsonObject("__hudLayout").entrySet()) {
                    if (entry.getValue().isJsonObject()) states.put(entry.getKey(), entry.getValue().getAsJsonObject());
                }
                vesence.utils.cfg.DraggableManager.getInstance().loadElementStates(states);
            }
        } catch (Throwable error) {
            System.err.println("[Bots] failed to restore HUD layout: " + error);
        }
    }

    private void show(BotSession session) {
        MinecraftClient mc = MinecraftClient.getInstance();
        mc.world = session.world();
        mc.player = session.player();
        mc.interactionManager = session.interaction();
        mc.crosshairTarget = null;
        mc.targetedEntity = null;
        ((BotMinecraftAccessor) mc).vesence$setWorld(mc.world, false);
        if (mc.player != null) {
            mc.player.input = new KeyboardInput(mc.options);
            mc.setCameraEntity(mc.player);
        }
        Screen stored = session.screen();
        if (stored instanceof LevelLoadingScreen loading) {
            // Still streaming chunks: keep its loading screen instead of a black void.
            mc.setScreen(loading);
        } else {
            mc.setScreen(stored);
            if (!(mc.currentScreen instanceof LevelLoadingScreen)
                    && mc.player != null && mc.player.networkHandler != null) {
                net.minecraft.client.world.ClientChunkLoadProgress progress =
                        ((vesence.mixin.BotPlayHandlerAccessor) mc.player.networkHandler).vesence$getChunkLoadProgress();
                if (progress != null) {
                    mc.setScreen(new LevelLoadingScreen(progress, LevelLoadingScreen.WorldEntryReason.OTHER));
                }
            }
        }
        session.setScreen(null);
    }

    /** While the main account is on screen, keeps its connection registered so it survives a switch. */
    private void markMain() {
        if (this.foreground != null) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        ClientPlayNetworkHandler handler = mc.getNetworkHandler();
        if (handler == null) return;
        ClientConnection connection = handler.getConnection();
        BotConnectionHolder holder = (BotConnectionHolder) connection;
        if (holder.vesence$bot() == null) {
            // packets queued for the vanilla batcher go first, the following ones use the session's batcher
            mc.getPacketApplyBatcher().apply();
            this.main.attach(connection, handler);
            holder.vesence$setBot(this.main);
        } else if (holder.vesence$bot() == this.main) {
            this.main.setHandler(handler);
        }
    }

    /** Called every frame next to the vanilla packet processing. */
    public void drainForeground() {
        if (BotContext.current() != null) return;
        PacketApplyBatcher batcher = view().batcher();
        if (batcher != null) batcher.apply();
    }

    public void send(BotSession session, String message) {
        if (session == null || message == null || message.isBlank()) return;
        run(session, () -> {
            MinecraftClient mc = MinecraftClient.getInstance();
            ClientPlayNetworkHandler handler = mc.player != null ? mc.player.networkHandler : session.handler();
            if (handler == null) return;
            if (message.startsWith("/")) handler.sendChatCommand(message.substring(1));
            else handler.sendChatMessage(message);
        });
    }

    /** Runs client code as if the given session were the current one. */
    public void run(BotSession session, Runnable action) {
        if (session == view() || BotContext.current() == session) {
            action.run();
        } else if (session.isConnected() && BotContext.enter(session)) {
            try {
                action.run();
            } finally {
                BotContext.exit(session);
            }
        }
    }

    /** A chat message the server sent to a session. */
    public void onChat(BotSession session, Text message) {
        String plain = message.getString();
        session.addChat(plain);
        autoLogin(session, plain);
        if (this.relayChat && isBackground(session) && session != this.main) {
            MutableText line = prefix(session).copy().append(message);
            MinecraftClient mc = MinecraftClient.getInstance();
            mc.send(() -> mc.inGameHud.getChatHud().addMessage(line));
        }
    }

    private void autoLogin(BotSession session, String message) {
        String password = session.password();
        if (session == this.main || password == null || password.isBlank()) return;
        String text = message.toLowerCase(Locale.ROOT);
        boolean asksRegister = text.contains("/reg") || text.contains("регистр") || text.contains("register");
        if (!session.registered() && asksRegister) {
            session.markRegistered();
            session.schedule("/register " + password + " " + password, System.currentTimeMillis() + LOGIN_DELAY);
        } else if (!session.loggedIn() && (text.contains("/login") || text.contains("/l ") || text.contains("авториз")
                || text.contains("войдите") || text.contains("залогин"))) {
            session.markLoggedIn();
            session.schedule("/login " + password, System.currentTimeMillis() + LOGIN_DELAY);
        }
    }

    private void runPending(BotSession session, long now) {
        String command = session.pendingCommand();
        if (command != null && now >= session.pendingCommandAt() && session.isConnected()) {
            session.schedule(null, 0L);
            send(session, command);
        }
    }

    public void tick() {
        if (this.ticking) return;
        // without any live bot the main account stays completely vanilla
        if (this.foreground == null && this.reconnects.isEmpty() && this.bots.values().stream()
                .allMatch(bot -> bot.state() == BotState.DISCONNECTED || bot.state() == BotState.ERROR)) {
            return;
        }
        this.ticking = true;
        try {
            long now = System.currentTimeMillis();
            markMain();
            runReconnects(now);
            if (this.foreground != null && !this.foreground.isConnected()) {
                BotSession lost = this.foreground;
                switchToMain();
                onLost(lost);
            }
            BotSession view = view();
            // Watchdog: a foreground bot stuck on Loading Terrain (its chunk is already here)
            // gets released instead of staring at a black loading screen forever.
            MinecraftClient mc = MinecraftClient.getInstance();
            if (this.foreground != null && mc.currentScreen instanceof LevelLoadingScreen
                    && mc.player != null && mc.world != null && mc.player.networkHandler != null) {
                var chunkPos = mc.player.getChunkPos();
                if (mc.world.isChunkLoaded(chunkPos.x, chunkPos.z)) {
                    vesence.mixin.BotPlayHandlerAccessor progress =
                            (vesence.mixin.BotPlayHandlerAccessor) mc.player.networkHandler;
                    progress.vesence$setPlayerLoaded();
                    progress.vesence$setChunkLoadProgress(null);
                    mc.setScreen(null);
                }
            }
            for (BotSession session : new ArrayList<>(this.bots.values())) {
                if (session != view) session.tick();
                runPending(session, now);
            }
            if (this.foreground != null) this.main.tick();
            BotAutoMiners.tick(this);
        } finally {
            this.ticking = false;
        }
    }

    public static Text prefix(BotSession session) {
        return Text.literal(session.name() + " ").formatted(Formatting.RED, Formatting.BOLD)
                .append(Text.literal("» ").formatted(Formatting.DARK_GRAY));
    }

    public static void notice(String message) {
        MinecraftClient mc = MinecraftClient.getInstance();
        mc.send(() -> {
            if (mc.inGameHud != null) mc.inGameHud.getChatHud().addMessage(Text.literal(message));
        });
    }

    public void shutdown() {
        if (this.foreground != null) switchToMain();
        captureProfile(view());
        save();
        for (BotSession session : this.bots.values()) session.disconnect();
        this.reconnects.clear();
    }

    public int onlineCount() {
        return (int) this.bots.values().stream().filter(BotSession::isConnected).count();
    }

    public int maxBots() {
        return this.maxBots;
    }

    public void setMaxBots(int maxBots) {
        this.maxBots = maxBots;
    }

    public void setRelayChat(boolean relayChat) {
        this.relayChat = relayChat;
    }

    private static File file() {
        return new File(VesencePaths.dataDirectory(), "bot_accounts.json");
    }

    public void save() {
        JsonArray array = new JsonArray();
        for (BotSession session : this.bots.values()) {
            JsonObject json = new JsonObject();
            json.addProperty("name", session.name());
            json.addProperty("ip", session.ip() == null ? "" : session.ip());
            json.addProperty("password", session.password() == null ? "" : session.password());
            json.addProperty("autoReconnect", session.autoReconnect());
            if (session.profile() != null) json.add("profile", session.profile().deepCopy());
            array.add(json);
        }
        try {
            File file = file();
            if (file.getParentFile() != null) file.getParentFile().mkdirs();
            Files.writeString(file.toPath(), array.toString(), StandardCharsets.UTF_8);
        } catch (Exception error) {
            System.err.println("[Bots] failed to save bots: " + error);
        }
    }

    private void load() {
        try {
            File file = file();
            if (!file.isFile()) return;
            for (JsonElement element : JsonParser.parseString(
                    Files.readString(file.toPath(), StandardCharsets.UTF_8)).getAsJsonArray()) {
                JsonObject json = element.getAsJsonObject();
                String name = json.has("name") ? json.get("name").getAsString() : "";
                if (!validName(name) || find(name) != null) continue;
                BotSession session = new BotSession(name);
                session.setIp(json.has("ip") ? json.get("ip").getAsString() : "");
                session.setPassword(json.has("password") ? json.get("password").getAsString() : "");
                session.setAutoReconnect(json.has("autoReconnect") && json.get("autoReconnect").getAsBoolean());
                if (json.has("profile") && json.get("profile").isJsonObject()) {
                    session.setProfile(json.getAsJsonObject("profile").deepCopy());
                }
                this.bots.put(name, session);
            }
        } catch (Exception error) {
            System.err.println("[Bots] failed to load saved bots: " + error);
        }
    }
}
