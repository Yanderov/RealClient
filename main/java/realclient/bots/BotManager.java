package realclient.bots;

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
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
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
import realclient.RealClient;
import realclient.bots.mine.BotRejoin;
import realclient.mixin.BotMinecraftAccessor;
import realclient.module.api.Module;
import realclient.module.api.setting.Setting;
import realclient.module.api.setting.impl.BindSettings;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.module.api.setting.impl.HueSetting;
import realclient.module.api.setting.impl.ListSetting;
import realclient.module.api.setting.impl.ModeSetting;
import realclient.module.api.setting.impl.MultiBooleanSetting;
import realclient.module.api.setting.impl.RangeSliderSetting;
import realclient.module.api.setting.impl.SliderSetting;
import realclient.module.api.setting.impl.StringSetting;
import realclient.module.api.setting.impl.ThemeSetting;
import realclient.utils.config.RealClientPaths;

/** All sessions of the running game: the main account plus up to "Max Bots" bots. */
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
    /** Last JSON actually applied per module: unchanged modules are not reloaded every bot tick. */
    private final Map<String, JsonElement> appliedModuleJson = new HashMap<>();
    /** Per-module snapshot cache: save() JSON is rebuilt only when a cheap fingerprint changes. */
    private final Map<String, Long> snapshotFingerprints = new HashMap<>();
    private final Map<String, JsonObject> snapshotCache = new HashMap<>();
    private JsonElement appliedHudJson;
    /** True only inside switchTo: autosave must not snapshot the half-switched state. */
    private boolean switching;
    private int maxBots = 5;
    private boolean relayChat;
    /** AntiSpam per-bot state: pending reconnect time, captured grief number, rejoin driver. */
    private final Map<String, Long> antiSpamReconnectAt = new HashMap<>();
    private final Map<String, Long> antiSpamPendingRejoin = new HashMap<>();
    private final Map<String, Long> antiSpamCooldownUntil = new HashMap<>();
    private final Map<String, Integer> antiSpamGrief = new HashMap<>();
    private final Map<String, BotRejoin> antiSpamRejoins = new HashMap<>();
    /** Crutch: freeze bot-session rotations right after switching to it (see startRotationFreeze). */
    private BotSession rotationFreezeSession;
    private long rotationFreezeDeadlineMs;
    private long rotationFreezeLastMoveMs;
    private float freezeYaw;
    private float freezePitch;
    private boolean rotationManualHold;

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
        session.setConfigFile(assignConfigFileName(session));
        initBotProfile(session, null);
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
        deleteBotConfigFile(session);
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
        if (session.error() == null) session.setError("Connection closed");
        session.setState(BotState.DISCONNECTED);
        session.clear();
        boolean again = scheduleReconnect(session);
        notice("§cBot §f" + session.name() + " §cdisconnected: §7" + session.error() + (again ? "§7, reconnecting…" : ""));
    }

    void onConnectFailed(BotSession session) {
        if (!this.bots.containsValue(session)) return;
        session.clear();
        boolean again = scheduleReconnect(session);
        notice("§cBot §f" + session.name() + " §cfailed to join: §7" + session.error() + (again ? "§7, retry in 5s" : ""));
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
        realclient.utils.gps.GpsController.stop();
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
        // Camera state is global and must never leak across accounts: a freecam or
        // free-look left running on the previous account teleports this camera to
        // foreign coordinates/angles ("camera flies away on bot switch").
        realclient.module.impl.movement.FreecamState.pos = null;
        realclient.module.impl.movement.FreecamState.prevPos = null;
        realclient.module.impl.movement.FreecamState.exiting = false;
        realclient.module.impl.movement.FreecamState.exitStartPos = null;
        try {
            realclient.module.impl.movement.FreeCam freeCam =
                    RealClient.get.manager.get(realclient.module.impl.movement.FreeCam.class);
            if (freeCam != null) freeCam.resetForSessionSwitch();
        } catch (Throwable ignored) {
        }
        try {
            realclient.module.impl.combat.aura.FreeCam newFreeCam =
                    RealClient.get.manager.get(realclient.module.impl.combat.aura.FreeCam.class);
            if (newFreeCam != null) newFreeCam.resetRuntimeState();
        } catch (Throwable ignored) {
        }
        try {
            realclient.module.impl.player.FreeLook freeLook =
                    RealClient.get.manager.get(realclient.module.impl.player.FreeLook.class);
            if (freeLook != null) freeLook.resetForSessionSwitch();
        } catch (Throwable ignored) {
        }
        show(session);
        // Mouse movement accumulated while BotsScreen was open would dump into the
        // first locked frame and spin this account's camera wildly. Drop it.
        try {
            realclient.mixin.MouseAccessor mouseAccessor = (realclient.mixin.MouseAccessor) (Object) mc.mouse;
            mouseAccessor.setCursorDeltaX(0.0);
            mouseAccessor.setCursorDeltaY(0.0);
        } catch (Throwable ignored) {
        }
        // Rotation/FreeLook state is per-account: never carry the previous session's aim
        // target (or free-look angles) into the one being opened.
        realclient.utils.rotation.impl.URotations.resetForSession();
        // Screens (BotsScreen included) stake attackCooldown=10000 in vanilla tick/lockCursor;
        // a session switch must not inherit that multi-minute attack block.
        mc.attackCooldown = 0;
        startRotationFreeze(session);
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

    /** Cheap allocation-free fingerprint of everything save() would write for a module. */
    private static long fingerprintModule(Module module) {
        long h = module.enable ? 1L : 0L;
        h = h * 31L + module.bind;
        for (Setting<?> setting : module.getSettings()) {
            if (setting instanceof BooleanSetting bool) {
                h = h * 31L + (bool.get() ? 1L : 0L);
            } else if (setting instanceof ModeSetting mode) {
                h = h * 31L + (mode.currentMode == null ? 0L : mode.currentMode.hashCode());
                for (String favorite : mode.getFavoriteModes()) {
                    h = h * 31L + (favorite == null ? 0L : favorite.hashCode());
                }
            } else if (setting instanceof SliderSetting slider) {
                h = h * 31L + Double.doubleToLongBits(slider.current);
            } else if (setting instanceof RangeSliderSetting range) {
                h = h * 31L + Double.doubleToLongBits(range.valueFrom);
                h = h * 31L + Double.doubleToLongBits(range.valueTo);
            } else if (setting instanceof BindSettings bind) {
                h = h * 31L + bind.key;
            } else if (setting instanceof StringSetting text) {
                h = h * 31L + (text.input == null ? 0L : text.input.hashCode());
            } else if (setting instanceof HueSetting hue) {
                h = h * 31L + Float.floatToIntBits(hue.current);
                h = h * 31L + Float.floatToIntBits(hue.saturation);
                h = h * 31L + Float.floatToIntBits(hue.brightness);
                h = h * 31L + Float.floatToIntBits(hue.alpha);
            } else if (setting instanceof MultiBooleanSetting multi) {
                for (BooleanSetting sub : multi.settings) {
                    h = h * 31L + (sub.get() ? 1L : 0L);
                }
            } else if (setting instanceof ListSetting list) {
                h = h * 31L + list.selected.hashCode();
            } else if (setting instanceof ThemeSetting theme) {
                h = h * 31L + (theme.get() == null ? 0L : theme.get().name().hashCode());
            }
        }
        return h;
    }

    /** Snapshot of every module's enabled state and settings, as a config file's "Features" object. */
    private JsonObject snapshotCurrent() {
        JsonObject profile = new JsonObject();
        if (RealClient.get == null || RealClient.get.manager == null) return profile;
        for (Module module : RealClient.get.manager.getModules()) {
            if (module instanceof realclient.module.impl.player.Bots) continue; // manager settings stay global
            try {
                long fingerprint = fingerprintModule(module);
                Long cached = this.snapshotFingerprints.get(module.name);
                JsonObject entry = cached != null && cached == fingerprint ? this.snapshotCache.get(module.name) : null;
                if (entry == null) {
                    entry = module.save();
                    this.snapshotFingerprints.put(module.name, fingerprint);
                    this.snapshotCache.put(module.name, entry);
                }
                profile.add(module.name, entry);
            } catch (RuntimeException error) {
                System.err.println("[Bots] failed to save profile of " + module.name + ": " + error);
            }
        }
        // Full per-session config: HUD layout (positions, element states and their settings)
        // belongs to this session too, not to the shared global config file.
        try {
            JsonObject hudLayout = new JsonObject();
            for (Map.Entry<String, JsonObject> entry
                    : realclient.utils.cfg.DraggableManager.getInstance().snapshotElementStates().entrySet()) {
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

    /** Runs a burst of background-bot ticks with ITS profile applied once, then restores the foreground. */
    public void tickBackgroundBurst(BotSession session, Runnable ticks) {
        if (session == null || session == view()) {
            ticks.run();
            return;
        }
        JsonObject foregroundProfile = snapshotCurrent();
        boolean restore = session.profile() != null;
        if (restore) {
            withModuleSoundsSuppressed(() -> applyProfile(session, true));
        }
        try {
            ticks.run();
        } finally {
            captureProfile(session);
            withModuleSoundsSuppressed(() -> applyProfileEntries(view(), foregroundProfile, true));
        }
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
            withModuleSoundsSuppressed(() -> applyProfile(session, true));
        }
        try {
            tick.run();
        } finally {
            captureProfile(session);
            withModuleSoundsSuppressed(() -> applyProfileEntries(view(), foregroundProfile, true));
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
        if (session.configFile() == null) session.setConfigFile(assignConfigFileName(session));
        // Reset means the same completely empty profile a brand-new bot gets.
        session.setProfile(new JsonObject());
        save();
        if (view() == session) {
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
        boolean previous = realclient.utils.render.utils.ClientSound.suppressModuleToggle;
        realclient.utils.render.utils.ClientSound.suppressModuleToggle = true;
        try {
            action.run();
        } finally {
            realclient.utils.render.utils.ClientSound.suppressModuleToggle = previous;
        }
    }

    private void disableAllModules() {
        if (RealClient.get == null || RealClient.get.manager == null) return;
        for (Module module : RealClient.get.manager.getModules()) {
            if (module instanceof realclient.module.impl.player.Bots) continue;
            if (!module.enable) continue;
            try {
                module.setState(false);
            } catch (RuntimeException error) {
                System.err.println("[Bots] failed to disable " + module.name + ": " + error);
            }
        }
    }

    private void applyProfile(BotSession session) {
        applyProfile(session, false);
    }

    private void applyProfile(BotSession session, boolean swapMode) {
        JsonObject profile = session.profile();
        if (profile == null || RealClient.get == null || RealClient.get.manager == null) return;
        this.applyingProfile = true;
        try {
            applyProfileEntries(session, profile, swapMode);
        } finally {
            this.applyingProfile = false;
        }
    }

    private void applyProfileEntries(BotSession session, JsonObject profile) {
        applyProfileEntries(session, profile, false);
    }

    private void applyProfileEntries(BotSession session, JsonObject profile, boolean swapMode) {
        boolean previousSwap = Module.PROFILE_SWAP_MODE;
        Module.PROFILE_SWAP_MODE = swapMode;
        try {
            applyProfileEntriesBody(session, profile);
        } finally {
            Module.PROFILE_SWAP_MODE = previousSwap;
        }
    }

    private void applyProfileEntriesBody(BotSession session, JsonObject profile) {
        boolean anyChanged = false;
        for (Module module : RealClient.get.manager.getModules()) {
            if (module instanceof realclient.module.impl.player.Bots) continue;
            // Bots never inherit GuiMove: it reads the physical keyboard, so a bot
            // walked while the user typed or browsed GUIs on the foreground account.
            if (session != this.main && module instanceof realclient.module.impl.movement.GuiMove) {
                if (module.enable) module.setState(false);
                this.appliedModuleJson.put(module.name, null);
                continue;
            }
            JsonElement saved = profile.get(module.name);
            boolean hasEntry = saved != null && saved.isJsonObject();
            JsonElement last = this.appliedModuleJson.get(module.name);
            boolean desiredEnabled = hasEntry
                    ? saved.getAsJsonObject().has("enable")
                            && saved.getAsJsonObject().get("enable").getAsBoolean()
                    : module.defaultEnabled;
            // The unchanged-skip must also compare the enable state: switchTo disables
            // every module before applying the target profile, so a module whose settings
            // happen to equal the previous session's was skipped and stayed OFF (defaulted).
            boolean unchanged = this.appliedModuleJson.containsKey(module.name)
                    && (hasEntry ? saved.equals(last) : last == null)
                    && module.enable == desiredEnabled;
            if (unchanged) continue;
            anyChanged = true;
            if (!hasEntry) {
                // A profile saved by an older build has no entry for a new module.
                module.setState(module.defaultEnabled);
                for (realclient.module.api.setting.Setting<?> setting : module.getSettings()) {
                    if (setting instanceof realclient.module.api.setting.impl.SliderSetting slider) {
                        slider.current = slider.defaultValue;
                    }
                }
                this.appliedModuleJson.put(module.name, null);
                continue;
            }
            boolean loaded = true;
            try {
                module.load(saved.getAsJsonObject());
            } catch (RuntimeException error) {
                loaded = false;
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
            if (loaded) this.appliedModuleJson.put(module.name, saved);
        }
        if (anyChanged) {
            try {
                realclient.wonderful.runtime.WonderfulRuntime.getInstance().enforceConflictsNow();
            } catch (Throwable ignored) {
            }
        }
        // Restore this session's HUD layout (positions + element settings).
        try {
            JsonElement hud = profile.has("__hudLayout") ? profile.get("__hudLayout") : null;
            if (hud != null && hud.isJsonObject() && !hud.equals(this.appliedHudJson)) {
                Map<String, JsonObject> states = new HashMap<>();
                for (Map.Entry<String, JsonElement> entry
                        : profile.getAsJsonObject("__hudLayout").entrySet()) {
                    if (entry.getValue().isJsonObject()) states.put(entry.getKey(), entry.getValue().getAsJsonObject());
                }
                realclient.utils.cfg.DraggableManager.getInstance().loadElementStates(states);
                this.appliedHudJson = hud.deepCopy();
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
        ((BotMinecraftAccessor) mc).realclient$setWorld(mc.world, false);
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
                        ((realclient.mixin.BotPlayHandlerAccessor) mc.player.networkHandler).realclient$getChunkLoadProgress();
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
        if (holder.realclient$bot() == null) {
            // packets queued for the vanilla batcher go first, the following ones use the session's batcher
            mc.getPacketApplyBatcher().apply();
            this.main.attach(connection, handler);
            holder.realclient$setBot(this.main);
        } else if (holder.realclient$bot() == this.main) {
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
        if (plain.toLowerCase(Locale.ROOT).replaceAll("§.", "").contains("не спамь")) {
            // Deferred: chat can arrive inside the session context (batcher apply).
            MinecraftClient.getInstance().send(() -> triggerAntiSpam(session));
        }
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
            // A stale session-switch freeze must not survive into the vanilla main session.
            clearRotationFreeze();
            return;
        }
        this.ticking = true;
        try {
            long now = System.currentTimeMillis();
            markMain();
            tickRotationFreeze(now);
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
                    realclient.mixin.BotPlayHandlerAccessor progress =
                            (realclient.mixin.BotPlayHandlerAccessor) mc.player.networkHandler;
                    progress.realclient$setPlayerLoaded();
                    progress.realclient$setChunkLoadProgress(null);
                    mc.setScreen(null);
                }
            }
            for (BotSession session : new ArrayList<>(this.bots.values())) {
                if (session != view) {
                    // Background bots tick in bursts (5 bot ticks, one context enter +
                    // one profile swap per burst, staggered per bot). Entering the bot
                    // context every client tick made Baritone see a world change 40x/sec
                    // (cache unload/load/save churn) and tanked foreground FPS.
                    if (now >= session.nextBackgroundBurstAt()) {
                        session.setNextBackgroundBurstAt(now + 250L);
                        session.tickBurst(5);
                    }
                }
                runPending(session, now);
                tickAntiSpamBot(session, now);
            }
            if (this.foreground != null) this.main.tick();
            BotAutoMiners.tick(this);
            // Background ticks drive the shared KeyBindings (AutoEat/AutoMine helpers):
            // resync them to the physical keyboard so a bot's attack/use never leaks
            // into the foreground account's vanilla input later this same tick.
            // Never while a screen is open: forcing the physical WASD state into the
            // bindings made the character walk while typing in chat/GUI fields.
            try {
                if (mc.currentScreen == null) {
                for (net.minecraft.client.option.KeyBinding key : new net.minecraft.client.option.KeyBinding[]{
                        mc.options.attackKey, mc.options.useKey, mc.options.jumpKey, mc.options.sneakKey,
                        mc.options.sprintKey, mc.options.forwardKey, mc.options.backKey,
                        mc.options.leftKey, mc.options.rightKey}) {
                    realclient.utils.world.FarmSlots.setPressed(key);
                }
                }
            } catch (Throwable ignored) {
            }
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

    // ---- per-bot config files (botconfig<N>.json in the configs folder) ----

    private static final Pattern BOT_CONFIG_NAME = Pattern.compile("botconfig\\d+\\.json");
    private static final Pattern BOT_NICK_CONFIG_NAME = Pattern.compile("bots/[^/]+/botconfig\\.json");

    static boolean isBotConfigFileName(String name) {
        return name != null && (BOT_CONFIG_NAME.matcher(name).matches()
                || BOT_NICK_CONFIG_NAME.matcher(name).matches());
    }

    /** Per-bot config lives in its own folder named after the bot: bots/<nickname>/botconfig.json */
    private String assignConfigFileName(BotSession session) {
        String nick = session == null ? "bot" : session.name().replaceAll("[^A-Za-z0-9_.-]", "_");
        if (nick.isBlank()) nick = "bot";
        return "bots/" + nick + "/botconfig.json";
    }

    /** Moves a legacy botconfig<N>.json profile into the bot's own nickname folder. */
    private void migrateLegacyBotConfig(BotSession session) {
        String current = session.configFile();
        if (current == null || !BOT_CONFIG_NAME.matcher(current).matches()) return;
        String target = assignConfigFileName(session);
        if (target.equals(current)) return;
        try {
            File from = botConfigPath(current);
            File to = botConfigPath(target);
            if (from.isFile() && !to.exists()) {
                if (to.getParentFile() != null) to.getParentFile().mkdirs();
                java.nio.file.Files.move(from.toPath(), to.toPath());
            }
            session.setConfigFile(target);
        } catch (Exception error) {
            System.err.println("[Bots] failed to migrate bot config " + current + ": " + error);
        }
    }

    private File botConfigPath(String configFile) {
        return new File(RealClientPaths.cheatConfigsDirectory(), configFile);
    }

    /**
     * Gives the session a profile from its own config file, a legacy embedded profile, or a
     * snapshot of what is on screen right now (first visit: the account then diverges).
     */
    private void initBotProfile(BotSession session, JsonObject legacy) {
        if (session.configFile() == null) session.setConfigFile(assignConfigFileName(session));
        migrateLegacyBotConfig(session);
        JsonObject fromFile = loadBotProfileFromFile(session.configFile());
        if (fromFile != null) {
            session.setProfile(fromFile);
            return;
        }
        if (legacy != null) {
            session.setProfile(legacy);
            writeBotProfileFile(session);
            return;
        }
        // Brand-new bot: a completely empty config. Every module starts off (except
        // the hidden service modules' defaults) with default slider values, in the
        // bot's own bots/<nickname>/ folder - nothing is copied from the main account.
        session.setProfile(new JsonObject());
        writeBotProfileFile(session);
    }

    private JsonObject loadBotProfileFromFile(String configFile) {
        if (!isBotConfigFileName(configFile)) return null;
        try {
            File file = botConfigPath(configFile);
            if (!file.isFile()) return null;
            JsonObject root = JsonParser.parseString(
                    Files.readString(file.toPath(), StandardCharsets.UTF_8)).getAsJsonObject();
            if (root.has("Features") && root.get("Features").isJsonObject()) {
                return root.getAsJsonObject("Features").deepCopy();
            }
            return root.deepCopy();
        } catch (Exception error) {
            System.err.println("[Bots] failed to load bot config " + configFile + ": " + error);
            return null;
        }
    }

    private void writeBotProfileFile(BotSession session) {
        if (session.configFile() == null || session.profile() == null) return;
        try {
            JsonObject root = new JsonObject();
            root.add("Features", session.profile().deepCopy());
            File file = botConfigPath(session.configFile());
            if (file.getParentFile() != null) file.getParentFile().mkdirs();
            Files.writeString(file.toPath(), root.toString(), StandardCharsets.UTF_8);
        } catch (Exception error) {
            System.err.println("[Bots] failed to save bot config " + session.configFile() + ": " + error);
        }
    }

    private void deleteBotConfigFile(BotSession session) {
        if (!isBotConfigFileName(session.configFile())) return;
        try {
            Files.deleteIfExists(botConfigPath(session.configFile()).toPath());
        } catch (Exception ignored) {
        }
    }

    // ---- AntiSpam: remember the grief, reconnect, rejoin it through the compass ----

    /**
     * Crutch for the switched-to bot snapping its head to the previous session's aim:
     * freeze foreground rotation writers (URotations + AngleConnection) until the user
     * moves the mouse (manual takeover — freeze then holds while this session stays on
     * screen) or 2s pass with no mouse input (automation resumes for watching the bot farm).
     * Background sessions are never frozen.
     */
    private void startRotationFreeze(BotSession session) {
        if (session == null || session == this.main || session.player() == null) {
            clearRotationFreeze();
            return;
        }
        this.rotationFreezeSession = session;
        this.rotationManualHold = false;
        this.rotationFreezeDeadlineMs = System.currentTimeMillis() + 2000L;
        this.rotationFreezeLastMoveMs = System.currentTimeMillis();
        this.freezeYaw = session.player().getYaw();
        this.freezePitch = session.player().getPitch();
        realclient.utils.rotation.impl.URotations.rotationFrozen = true;
    }

    private void clearRotationFreeze() {
        this.rotationFreezeSession = null;
        this.rotationManualHold = false;
        realclient.utils.rotation.impl.URotations.rotationFrozen = false;
    }

    private void tickRotationFreeze(long now) {
        BotSession session = this.rotationFreezeSession;
        if (session == null) return;
        if (view() != session) {
            clearRotationFreeze();
            return;
        }
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null) return;
        float dYaw = Math.abs(net.minecraft.util.math.MathHelper.wrapDegrees(mc.player.getYaw() - this.freezeYaw));
        float dPitch = Math.abs(mc.player.getPitch() - this.freezePitch);
        if (dYaw > 0.01F || dPitch > 0.01F) {
            // While frozen only the mouse can move the view: the user took over manually.
            this.rotationManualHold = true;
            this.rotationFreezeLastMoveMs = now;
            this.freezeYaw = mc.player.getYaw();
            this.freezePitch = mc.player.getPitch();
        } else if (!this.rotationManualHold && now >= this.rotationFreezeDeadlineMs) {
            clearRotationFreeze();
        } else if (this.rotationManualHold && now - this.rotationFreezeLastMoveMs > 2000L) {
            // Manual hold expires: a one-time snap (e.g. from an unfrozen writer right
            // after the switch) must not disable the freeze for the whole session.
            clearRotationFreeze();
        }
    }

    private boolean antiSpamEnabledFor(BotSession session) {
        if (session == null || session == this.main) return false;
        JsonObject profile = session.profile();
        if (profile == null) return false;
        JsonElement entry = profile.get("AntiSpam");
        return entry != null && entry.isJsonObject()
                && entry.getAsJsonObject().has("enable")
                && entry.getAsJsonObject().get("enable").getAsBoolean();
    }

    /** Grief/delay values live in the bot's own AntiSpam profile entry (the module itself is gone). */
    private int antiSpamProfileInt(BotSession session, String key, int fallback) {
        try {
            JsonObject profile = session == null ? null : session.profile();
            if (profile == null || !profile.has("AntiSpam")) return fallback;
            JsonObject entry = profile.getAsJsonObject("AntiSpam");
            if (!entry.has("Settings")) return fallback;
            JsonObject settings = entry.getAsJsonObject("Settings");
            return settings.has(key) ? (int) Math.round(settings.get(key).getAsDouble()) : fallback;
        } catch (Throwable ignored) {
            return fallback;
        }
    }

    private long antiSpamProfileDelayMs(BotSession session) {
        try {
            JsonObject profile = session == null ? null : session.profile();
            if (profile == null || !profile.has("AntiSpam")) return 2000L;
            JsonObject entry = profile.getAsJsonObject("AntiSpam");
            if (!entry.has("Settings")) return 2000L;
            JsonObject settings = entry.getAsJsonObject("Settings");
            String key = "Reconnect Delay (sec)";
            return settings.has(key) ? Math.round(settings.get(key).getAsDouble() * 1000.0) : 2000L;
        } catch (Throwable ignored) {
            return 2000L;
        }
    }

    /** Server said "не спамь": capture the grief before leaving, reconnect, then rejoin it. */
    public void triggerAntiSpam(BotSession session) {
        if (session == null || session == this.main || !antiSpamEnabledFor(session)) return;
        String key = session.name();
        long now = System.currentTimeMillis();
        if (now < this.antiSpamCooldownUntil.getOrDefault(key, 0L)
                || this.antiSpamReconnectAt.containsKey(key)
                || this.antiSpamPendingRejoin.containsKey(key)) {
            return;
        }
        int[] grief = {-1};
        run(session, () -> grief[0] = BotRejoin.detectCurrentGrief());
        if (grief[0] <= 0) {
            grief[0] = antiSpamProfileInt(session, "Grief Number", 49);
        }
        this.antiSpamGrief.put(key, grief[0]);
        long delayMs = antiSpamProfileDelayMs(session);
        notice("§7[AntiSpam] §f" + key + " §7— reconnecting to grief #" + grief[0] + "…");
        disconnect(session);
        this.antiSpamReconnectAt.put(key, now + delayMs);
    }

    private void tickAntiSpamBot(BotSession session, long now) {
        String key = session.name();
        Long at = this.antiSpamReconnectAt.get(key);
        if (at != null) {
            if (now < at) return;
            this.antiSpamReconnectAt.remove(key);
            if (!session.isConnected() && session.ip() != null) {
                if (session.state() == BotState.ERROR) session.setState(BotState.DISCONNECTED);
                session.connect(session.ip());
            }
            this.antiSpamPendingRejoin.put(key, now);
            return;
        }
        if (!this.antiSpamPendingRejoin.containsKey(key) || !session.isInWorld()) return;
        BotRejoin rejoin = this.antiSpamRejoins.computeIfAbsent(key, ignored -> new BotRejoin());
        int grief = this.antiSpamGrief.getOrDefault(key, -1);
        run(session, () -> {
            if (!rejoin.active()) rejoin.start(grief > 0 ? grief : null);
            rejoin.tick();
        });
        if (!rejoin.active()) {
            this.antiSpamPendingRejoin.remove(key);
            this.antiSpamCooldownUntil.put(key, now + 10_000L);
        }
    }

    private static File file() {
        return new File(RealClientPaths.dataDirectory(), "bot_accounts.json");
    }

    public void save() {
        JsonArray array = new JsonArray();
        for (BotSession session : this.bots.values()) {
            JsonObject json = new JsonObject();
            json.addProperty("name", session.name());
            json.addProperty("ip", session.ip() == null ? "" : session.ip());
            json.addProperty("password", session.password() == null ? "" : session.password());
            json.addProperty("autoReconnect", session.autoReconnect());
            if (session.configFile() != null) json.addProperty("configFile", session.configFile());
            writeBotProfileFile(session);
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
                String configFile = json.has("configFile") && json.get("configFile").isJsonPrimitive()
                        ? json.get("configFile").getAsString() : null;
                if (isBotConfigFileName(configFile)) {
                    session.setConfigFile(configFile);
                }
                JsonObject legacy = json.has("profile") && json.get("profile").isJsonObject()
                        ? json.get("profile").getAsJsonObject().deepCopy() : null;
                this.bots.put(name, session);
                initBotProfile(session, legacy);
            }
        } catch (Exception error) {
            System.err.println("[Bots] failed to load saved bots: " + error);
        }
    }
}
