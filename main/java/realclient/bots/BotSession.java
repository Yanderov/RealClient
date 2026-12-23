package realclient.bots;

import com.google.gson.JsonObject;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.Input;
import net.minecraft.client.input.KeyboardInput;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.network.ClientPlayerInteractionManager;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.DisconnectionInfo;
import net.minecraft.network.PacketApplyBatcher;
import net.minecraft.network.packet.c2s.play.ClientTickEndC2SPacket;
import net.minecraft.text.Text;
import net.minecraft.util.PlayerInput;
import net.minecraft.util.math.ChunkSectionPos;
import realclient.event.EventManager;
import realclient.event.lifecycle.ClientTickEvent;
import realclient.event.player.EventInput;
import realclient.mixin.BotPlayHandlerAccessor;
import realclient.module.impl.combat.newreleon.NEWCombatRuntime;
import realclient.module.impl.combat.newreleon.NEWTriggerSprintCoordinator;
import realclient.module.impl.combat.newreleon.event.impl.NEWTickEvent;

/** One account inside the running game: its connection and the client objects that belong to it. */
public final class BotSession {
    private static final int CHAT_LIMIT = 60;

    private final String name;
    private volatile String ip;
    private String password = "";
    private boolean autoReconnect;
    private volatile BotState state = BotState.DISCONNECTED;
    private volatile ClientConnection connection;
    private ClientPlayNetworkHandler handler;
    private ClientPlayerEntity player;
    private ClientWorld world;
    private ClientPlayerInteractionManager interaction;
    private Screen screen;
    private PacketApplyBatcher batcher;
    private Text tabHeader;
    private final Deque<String> chat = new ArrayDeque<>();
    private long connectedAt;
    private long nextRespawnAt;
    private long nextBackgroundBurstAt;
    private volatile String error;
    private String actionBar;
    private long actionBarAt;
    private String pendingCommand;
    private long pendingCommandAt;
    private boolean registered;
    private boolean loggedIn;
    /**
     * This account's own module configuration (enabled features and every setting), saved as
     * the same JSON a config file uses. Two sessions never share the object.
     */
    private JsonObject profile;
    /** This session's own boss bars (the live HUD map is swapped in/out per tick). */
    private java.util.Map<java.util.UUID, net.minecraft.entity.boss.BossBar> bossBars = new java.util.HashMap<>();
    /** This bot's own config file (botconfig<N>.json in the configs folder); null until assigned. */
    private String configFile;

    BotSession(String name) {
        this.name = name;
        this.nextBackgroundBurstAt = System.currentTimeMillis() + Math.abs(name.hashCode() % 250);
    }

    long nextBackgroundBurstAt() {
        return this.nextBackgroundBurstAt;
    }

    void setNextBackgroundBurstAt(long at) {
        this.nextBackgroundBurstAt = at;
    }

    public JsonObject profile() {
        return this.profile;
    }

    public void setProfile(JsonObject profile) {
        this.profile = profile;
    }

    java.util.Map<java.util.UUID, net.minecraft.entity.boss.BossBar> bossBars() {
        return this.bossBars;
    }

    void setBossBars(java.util.Map<java.util.UUID, net.minecraft.entity.boss.BossBar> bossBars) {
        this.bossBars = bossBars;
    }

    public String configFile() {
        return this.configFile;
    }

    void setConfigFile(String configFile) {
        this.configFile = configFile;
    }

    void connect(String address) {
        if (this.state == BotState.CONNECTED || this.state == BotState.CONNECTING) return;
        this.ip = address;
        this.state = BotState.CONNECTING;
        this.error = null;
        this.actionBar = null;
        this.pendingCommand = null;
        this.registered = false;
        this.loggedIn = false;
        this.batcher = new PacketApplyBatcher(Thread.currentThread());
        BotConnector.connect(this, address);
    }

    void disconnect() {
        if (this.state == BotState.DISCONNECTED) return;
        ClientConnection active = this.connection;
        if (active != null && active.isOpen()) active.disconnect(Text.literal("Disconnected"));
        clear();
        this.state = BotState.DISCONNECTED;
    }

    /** Takes over the connection the main account is already playing on. */
    void attach(ClientConnection connection, ClientPlayNetworkHandler handler) {
        this.connection = connection;
        this.handler = handler;
        this.batcher = new PacketApplyBatcher(Thread.currentThread());
        this.state = BotState.CONNECTED;
    }

    void tick() {
        ClientConnection active = this.connection;
        if (active == null) return;
        if (!active.isOpen()) {
            if (this.error == null) {
                DisconnectionInfo info = active.getDisconnectionInfo();
                if (info != null && info.reason() != null) this.error = info.reason().getString();
            }
            BotManager.get().onLost(this);
            return;
        }
        if (!BotContext.enter(this)) return;
        try {
            if (this.batcher != null) this.batcher.apply();
            MinecraftClient mc = MinecraftClient.getInstance();
            if (mc.interactionManager != null && mc.player != null && mc.world != null) {
                tickWorld(mc, active);
            } else if (active.isOpen()) {
                active.tick();
            }
        } catch (Throwable failure) {
            this.error = "Ошибка: " + failure;
            System.err.println("[Bots] " + this.name + ": " + failure);
            failure.printStackTrace();
            active.disconnect(Text.literal("Bot crashed"));
        } finally {
            BotContext.exit(this);
        }
    }

    private void tickWorld(MinecraftClient mc, ClientConnection active) {
        tickWorldOnce(mc, active);
    }

    /**
     * Burst ticking for background bots: one context enter + one profile swap for
     * several bot ticks. Entering/exiting (and Baritone seeing a world change, plus
     * full profile apply/restore) every single client tick was what tanked FPS on
     * the foreground account after adding a bot.
     */
    void tickBurst(int ticks) {
        ClientConnection active = this.connection;
        if (active == null) return;
        if (!active.isOpen()) {
            if (this.error == null) {
                DisconnectionInfo info = active.getDisconnectionInfo();
                if (info != null && info.reason() != null) this.error = info.reason().getString();
            }
            BotManager.get().onLost(this);
            return;
        }
        if (!BotContext.enter(this)) return;
        try {
            if (this.batcher != null) this.batcher.apply();
            MinecraftClient mc = MinecraftClient.getInstance();
            if (mc.interactionManager != null && mc.player != null && mc.world != null) {
                BotManager.get().tickBackgroundBurst(this, () -> {
                    for (int i = 0; i < ticks; i++) {
                        tickWorldOnce(mc, active);
                    }
                });
            } else if (active.isOpen()) {
                active.tick();
            }
        } catch (Throwable failure) {
            this.error = "Ошибка: " + failure;
            System.err.println("[Bots] " + this.name + ": " + failure);
            failure.printStackTrace();
            active.disconnect(Text.literal("Bot crashed"));
        } finally {
            BotContext.exit(this);
        }
    }

    private void tickWorldOnce(MinecraftClient mc, ClientConnection active) {
        mc.interactionManager.tick();
        if (mc.world == null || mc.player == null || !active.isOpen()) return;

        // Vanilla waits until the renderer has built the player's chunk; the renderer shows another world here.
        BotPlayHandlerAccessor loading = (BotPlayHandlerAccessor) mc.player.networkHandler;
        if (loading.realclient$getChunkLoadProgress() != null && mc.world.isChunkLoaded(
                ChunkSectionPos.getSectionCoord(mc.player.getBlockX()),
                ChunkSectionPos.getSectionCoord(mc.player.getBlockZ()))) {
            loading.realclient$setPlayerLoaded();
            loading.realclient$setChunkLoadProgress(null);
        }
        if (mc.player.isDead() && this != BotManager.get().main()) {
            long now = System.currentTimeMillis();
            if (now >= this.nextRespawnAt) {
                this.nextRespawnAt = now + 1500L;
                mc.player.requestRespawn();
            }
        }
        // a background player must not follow the keyboard of the account on screen
        if (mc.player.input instanceof KeyboardInput) mc.player.input = new Input();
        mc.world.tickEntities();
        mc.world.runQueuedChunkUpdates();
        mc.world.getChunkManager().getLightingProvider().doLightUpdates();
        EventManager.call(new ClientTickEvent(mc));
        NEWCombatRuntime.postEvent(new NEWTickEvent.NEWPre(mc));
        driveBotInput(mc);
        if (mc.player != null) {
            mc.player.tick();
        }
        NEWCombatRuntime.postEvent(new NEWTickEvent.NEWPost(mc));
        active.send(ClientTickEndC2SPacket.INSTANCE);
    }

    /**
     * Background bots get a plain Input (never the real keyboard), so KeyboardInput.tick —
     * the only place EventInput is posted — never runs for them and movement modules
     * (CropFarmer & friends) stood still until the bot was focused. Drive EventInput here
     * exactly like KeyboardInputMixin does for the foreground player and apply the result.
     */
    private void driveBotInput(MinecraftClient mc) {
        if (mc.player == null || mc.player.input == null) return;
        PlayerInput current = mc.player.input.playerInput;
        float forward = movementMultiplier(current.forward(), current.backward());
        float strafe = movementMultiplier(current.left(), current.right());
        EventInput event = new EventInput(forward, strafe, current.jump(), current.sneak(), current.sprint(), 0.3);
        EventManager.call(event);
        PlayerInput modified = new PlayerInput(
                event.getForward() > 0.0F,
                event.getForward() < 0.0F,
                event.getStrafe() > 0.0F,
                event.getStrafe() < 0.0F,
                event.isJump(),
                event.isSneak(),
                event.isSprint());
        mc.player.input.playerInput = NEWTriggerSprintCoordinator.INSTANCE.apply(modified);
    }

    private static float movementMultiplier(boolean positive, boolean negative) {
        if (positive == negative) return 0.0F;
        return positive ? 1.0F : -1.0F;
    }

    void addChat(String line) {
        if (line == null || line.isBlank()) return;
        synchronized (this.chat) {
            this.chat.addLast(line);
            while (this.chat.size() > CHAT_LIMIT) this.chat.removeFirst();
        }
    }

    public List<String> lastChat(int count) {
        synchronized (this.chat) {
            List<String> all = new ArrayList<>(this.chat);
            return all.subList(Math.max(0, all.size() - count), all.size());
        }
    }

    public boolean isConnected() {
        ClientConnection active = this.connection;
        return this.state == BotState.CONNECTED && active != null && active.isOpen();
    }

    public boolean isInWorld() {
        return isConnected() && this.world != null && this.player != null && this.interaction != null;
    }

    void clear() {
        if (this.batcher != null) this.batcher.close();
        this.batcher = null;
        this.player = null;
        this.world = null;
        this.interaction = null;
        this.handler = null;
        this.connection = null;
        this.screen = null;
        this.tabHeader = null;
        this.nextRespawnAt = 0L;
        this.actionBar = null;
        this.pendingCommand = null;
        this.pendingCommandAt = 0L;
    }

    void setState(BotState state) {
        this.state = state;
        if (state == BotState.CONNECTED) this.connectedAt = System.currentTimeMillis();
    }

    public long onlineMillis() {
        return this.state != BotState.CONNECTED ? 0L : System.currentTimeMillis() - this.connectedAt;
    }

    public String name() {
        return this.name;
    }

    public String ip() {
        return this.ip;
    }

    void setIp(String ip) {
        this.ip = ip;
    }

    public String password() {
        return this.password;
    }

    void setPassword(String password) {
        this.password = password;
    }

    public boolean autoReconnect() {
        return this.autoReconnect;
    }

    void setAutoReconnect(boolean autoReconnect) {
        this.autoReconnect = autoReconnect;
    }

    public BotState state() {
        return this.state;
    }

    public ClientConnection connection() {
        return this.connection;
    }

    void setConnection(ClientConnection connection) {
        this.connection = connection;
    }

    public ClientPlayNetworkHandler handler() {
        return this.handler;
    }

    void setHandler(ClientPlayNetworkHandler handler) {
        this.handler = handler;
    }

    public ClientPlayerEntity player() {
        return this.player;
    }

    void setPlayer(ClientPlayerEntity player) {
        this.player = player;
    }

    public ClientWorld world() {
        return this.world;
    }

    void setWorld(ClientWorld world) {
        this.world = world;
    }

    public ClientPlayerInteractionManager interaction() {
        return this.interaction;
    }

    void setInteraction(ClientPlayerInteractionManager interaction) {
        this.interaction = interaction;
    }

    public Screen screen() {
        return this.screen;
    }

    void setScreen(Screen screen) {
        this.screen = screen;
    }

    public PacketApplyBatcher batcher() {
        return this.batcher;
    }

    public Text tabHeader() {
        return this.tabHeader;
    }

    public void setTabHeader(Text header) {
        this.tabHeader = header;
    }

    public String error() {
        return this.error;
    }

    public void setError(String error) {
        this.error = error;
    }

    public String actionBar() {
        return this.actionBar;
    }

    public long actionBarAt() {
        return this.actionBarAt;
    }

    public void setActionBar(String text) {
        this.actionBar = text;
        this.actionBarAt = System.currentTimeMillis();
    }

    String pendingCommand() {
        return this.pendingCommand;
    }

    long pendingCommandAt() {
        return this.pendingCommandAt;
    }

    void schedule(String command, long at) {
        this.pendingCommand = command;
        this.pendingCommandAt = at;
    }

    boolean registered() {
        return this.registered;
    }

    void markRegistered() {
        this.registered = true;
    }

    boolean loggedIn() {
        return this.loggedIn;
    }

    void markLoggedIn() {
        this.loggedIn = true;
    }
}
