package realclient;

import java.io.File;

import lombok.Generated;
import lombok.Getter;
import lombok.Setter;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import ru.fruzz.xtzprotect.sdk.annotations.Exclude;
import ru.fruzz.xtzprotect.sdk.annotations.Initialize;
import ru.fruzz.xtzprotect.sdk.annotations.Native;
import realclient.event.EventInit;
import realclient.event.EventManager;
import realclient.event.impl.EventChangeWorld;
import realclient.event.render.RenderEvent;
import realclient.module.api.GuiManager;
import realclient.module.api.ModuleManager;
import realclient.utils.rotation.ComponentManager;

import realclient.renderengine.GlContextManager;
import realclient.renderengine.providers.GlState;
import realclient.renderengine.providers.GlBackend;
import realclient.renderengine.render.Renderer2D;
import realclient.utils.cfg.ConfigManager;
import realclient.utils.proxy.ProxyConfig;
import realclient.utils.commands.CommandBootstrap;
import realclient.utils.commands.CommandHandler;
import realclient.utils.config.friend.FriendManager;
import realclient.utils.render.animation.util.AnimationSystem;

import realclient.utils.render.ResourceManager;
import realclient.utils.render.text.FontRegistry;
import realclient.utils.render.ttf.TtfStartupPreloader;
import realclient.utils.render.math.animation.anim2.Animation;
import realclient.utils.render.math.animation.anim.util.Animation2;
import realclient.utils.render.math.animation.anim2.Easing;

@Environment(EnvType.CLIENT)
@Initialize
@Native
@Getter
@Setter
public class RealClient implements ClientModInitializer {
    public static RealClient get;
    public ModuleManager manager;
    public final String name = "RealClient";
    public static Animation alpha = new Animation(Easing.EASE_OUT_SINE, 1500L);
    public static Animation2 animation = new Animation2();
    public static Animation2 alphaPC = new Animation2();
    public final String version = "v1";
    public final File root = resolveRootDirectory();
    public static final String rootRes = "realclient";
    @Getter
    @Setter
    private static volatile boolean modInitialized = false;
    private static volatile boolean initialized = false;
    public GuiManager guiManager;
    public FriendManager friendManager;
    public ComponentManager componentManager;
    public ConfigManager configManager;
    private static GlBackend backend;
    private static Renderer2D renderer2D;
    private static volatile boolean fontsInitialized = false;
    @Getter
    @Setter
    private static volatile long renderFrameId = 0L;

    private static File resolveRootDirectory() {
        // Everything client-related lives in the launcher's game folder (C:\RealClient by default):
        // the launcher passes -Drealclient.root=<gameDirectory>. The old realclient.root property is
        // still honored for dev runs. No game directory known (bare dev launch): C:\RealClient.
        String override = System.getProperty("realclient.root", "").trim();
        if (!override.isEmpty()) return new File(override);
        String legacy = System.getProperty("realclient.root", "").trim();
        if (!legacy.isEmpty()) return new File(legacy);
        return new File("C:\\", "RealClient\\");
    }

    public static Renderer2D getRenderer() {
        return renderer2D;
    }

    @Initialize
    public void onInitializeClient() {
        get = this;
        realclient.utils.config.RealClientPaths.migrateLegacyLayout();
        FontRegistry.preload();
        TtfStartupPreloader.register();
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents.CLIENT_STARTED.register(
                realclient.utils.debug.NarratorFreezeFix::apply);
        // Module.mc (and the other cached-client statics) may have captured null if their
        // classes initialized before the MinecraftClient instance existed (mixin-driven
        // early class loading). Rebind them to the real instance once the client started.
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents.CLIENT_STARTED.register(client -> {
            realclient.module.api.Module.mc = client;
            realclient.renderengine.render.Renderer2D.mc = client;
            realclient.module.api.GuiManager.mc = client;
            realclient.utils.config.GuiManager.mc = client;
            realclient.renderengine.utils.MathHelper.mc = client;
        });
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(
                client -> realclient.module.impl.visuals.Beautify.tickFont());
        if (Boolean.getBoolean("realclient.auditMixins") || Boolean.getBoolean("realclient.auditMixins")) {
            // developer check: load every mixin target now so a broken injection shows at startup, not mid-game
            net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents.CLIENT_STARTED.register(client -> {
                org.spongepowered.asm.mixin.MixinEnvironment.getCurrentEnvironment().audit();
                System.out.println("[RealClient] Mixin audit finished");
            });
        }
        // Onest Medium (the main menu font) for chat and all vanilla text; can be switched off in Resource Packs
        FabricLoader.getInstance().getModContainer("realclient").ifPresent(container ->
                net.fabricmc.fabric.api.resource.ResourceManagerHelper.registerBuiltinResourcePack(
                        net.minecraft.util.Identifier.of("realclient", "realclient_font"), container,
                        net.minecraft.text.Text.literal("RealClient Font"),
                        net.fabricmc.fabric.api.resource.ResourcePackActivationType.DEFAULT_ENABLED));

        if (FabricLoader.getInstance().isDevelopmentEnvironment()
                || Boolean.getBoolean("realclient.debug.watchdog") || Boolean.getBoolean("realclient.debug.watchdog")) {
            try {
                realclient.utils.debug.FreezeWatchdog.start();
            } catch (Throwable t) {
                System.err.println("[RealClient] Failed to start FreezeWatchdog: " + t.getMessage());
            }
        }

        realclient.module.impl.visuals.custompet.CustomPetRegistry.register();
        net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry.register(
                realclient.module.impl.visuals.custompet.CustomPetRegistry.CUSTOM_PET,
                realclient.module.impl.visuals.custompet.CustomPetRenderer::new);

        manager = new ModuleManager();
        manager.init();
        realclient.testbridge.TestBridgeServer.startIfEnabled();
        realclient.utils.debug.BooleanDescriptionHotReload.start(manager);

        realclient.hmi.LuaTestHMI.init();

        friendManager = new FriendManager();
        FriendManager.init();
        componentManager = new ComponentManager();
        componentManager.init();

        realclient.wonderful.runtime.WonderfulRuntime.bootstrap();

        configManager = new ConfigManager();
        realclient.ui.SettingsWindow.preload();

        ProxyConfig.load();
        guiManager = new GuiManager();
        guiManager.init();

        CommandBootstrap.initialize();
        CommandHandler.getInstance().initialize();
        EventManager.register(CommandHandler.getInstance());
        EventManager.register(realclient.utils.silentrot.combat.ServerTickClock.INSTANCE);
        EventManager.register(realclient.utils.silentrot.combat.SentSprintState.INSTANCE);
        EventManager.register(realclient.utils.silentrot.automation.AutomationCoordinator.INSTANCE);
        realclient.utils.waypoint.WaypointManager.getInstance().load();
        EventManager.register(realclient.utils.waypoint.WaypointManager.getInstance());
        EventManager.register(realclient.utils.waypoint.EventWaypointStorage.getInstance());
        EventManager.register(realclient.utils.gps.GpsController.INSTANCE);
        // HandlerProcessor in donor constructs these in this exact order.
        EventManager.register(realclient.module.impl.extra.assistant.InventoryHandler.INSTANCE);
        EventManager.register(new realclient.utils.swap.SwapManager.Ticker());
        EventManager.register(realclient.module.impl.extra.assistant.UseableHandler.INSTANCE);
        EventManager.register(realclient.module.impl.extra.assistant.StopHandler.INSTANCE);
        EventManager.register(realclient.module.impl.combat.aura.crit.CritPlayerTickBridge.INSTANCE);

        realclient.wui.client.ui.MenuPanel.registerRenderHook();
        realclient.ui.MainScreen.registerEventHandler();
        EventManager.register(this);

        if (configManager != null) {
            configManager.load();
            if (configManager.findConfig("default") != null) {
                if (!configManager.loadConfig("default")) {
                    configManager.saveConfig("default");
                }
            } else {
                // first launch: every function starts switched off; only the hidden service modules
                // (custom chat / tab, click GUI and the like) are switched on right below, plus Discord
                // Rich Presence, which is not a game function and is expected to show for every player
                realclient.module.impl.misc.DiscordRCP rpc = manager.get(realclient.module.impl.misc.DiscordRCP.class);
                if (rpc != null && !rpc.enable) rpc.setState(true);
                configManager.saveConfig("default");
            }
            // modules hidden from the GUI (Hud, Custom Chat/Tab) cannot be switched back on by hand
            for (realclient.module.api.Module module : manager.module) {
                if (module.hiddenFromGui && module.defaultEnabled && !module.enable) module.setState(true);
            }
            realclient.module.impl.visuals.Hud hud = manager.get(realclient.module.impl.visuals.Hud.class);
            if (hud != null) {
                hud.loadPersistentState();
            }
        }

        realclient.module.impl.misc.DiscordRCP discordRpc = manager.get(realclient.module.impl.misc.DiscordRCP.class);
        if (discordRpc != null) {
            discordRpc.scheduleLaunchNotification();
        }

        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            if (configManager != null) {
                configManager.flushAutoSave();
            }
        }, "realclient-config-shutdown"));

        modInitialized = true;
    }

    @Exclude
    public static void ensureRendererInitialized() {
        GlContextManager.onRenderFrame();
        if (!initialized) {
            onInit();
        }
    }

    private static synchronized void onInit() {
        if (initialized) return;
        try {
            backend = new GlBackend();
            renderer2D = new Renderer2D(backend);
            GlContextManager.initialize();
            FontRegistry.initialize(backend, renderer2D);
            initialized = true;
            System.out.println("[RealClient] MSDF font system initialized successfully");
        } catch (Throwable failure) {

            System.err.println("[RealClient] Renderer initialization failed; retrying cleanly: " + failure);
            try { if (renderer2D != null) renderer2D.reset(); } catch (Throwable ignored) { }
            try { if (backend != null) backend.destroy(); } catch (Throwable ignored) { }
            FontRegistry.reset();
            backend = null;
            renderer2D = null;
            initialized = false;
        }
    }

    @Exclude
    public static void invalidateGlContext() {
        System.out.println("[RealClient] OpenGL context lost - invalidating all cached GL resources");
        realclient.renderengine.MainFramebufferBridge.reset();
        realclient.renderengine.render.TorusReflectionRenderer.reset();
        if (backend != null) {
            try { backend.destroy(); } catch (Exception e) { System.err.println("[RealClient] Error destroying backend: " + e.getMessage()); }
            backend = null;
        }
        if (renderer2D != null) {
            renderer2D.reset();
            renderer2D = null;
        }
        ResourceManager.clearCache();
        Renderer2D.clearImageTextureCache();
        FontRegistry.reset();

        initialized = false;
        fontsInitialized = false;
    }

    @Exclude
    public static void onRender() {

        realclient.utils.debug.FreezeWatchdog.beat("render");
        GlContextManager.onRenderFrame();
        if (modInitialized) {
            long frameSection = realclient.utils.debug.FreezeWatchdog.sectionEnter("render.frame");
            try {
                MinecraftClient client = MinecraftClient.getInstance();
                if (client == null || client.getWindow() == null) {
                    return;
                }

                renderFrameId++;
                realclient.renderengine.render.Renderer2D.nextBlurEpoch();
                AnimationSystem.getInstance().tickOnceForFrame(renderFrameId);
                ensureRendererInitialized();
                // RenderEvent fires only while the live ClickGUI (wui MenuPanel) is open.
                if (!(client.currentScreen instanceof realclient.wui.client.ui.MenuPanel)) {
                    return;
                }

                int width = client.getWindow().getFramebufferWidth();
                int height = client.getWindow().getFramebufferHeight();
                if (width <= 0 || height <= 0) {
                    return;
                }

                GlState.Snapshot snapshot = GlState.push();
                try {
                    realclient.renderengine.MainFramebufferBridge.bind(client);
                    ensureRendererInitialized();
                    if (!initialized || renderer2D == null) {
                        return;
                    }

                    boolean rendererBegun = false;
                    try {
                        long beginSection = realclient.utils.debug.FreezeWatchdog.sectionEnter("renderer2d.begin.render");
                        try {
                            renderer2D.begin(width, height);
                        } finally {
                            realclient.utils.debug.FreezeWatchdog.sectionExit("renderer2d.begin.render", beginSection);
                        }
                        rendererBegun = true;
                        try {
                            EventManager.call(new RenderEvent(client, renderer2D, FontRegistry.SF_MEDIUM, width, height));
                        } finally {
                            if (rendererBegun) {
                                long endSection = realclient.utils.debug.FreezeWatchdog.sectionEnter("renderer2d.end.render");
                                try {
                                    renderer2D.end();
                                } finally {
                                    realclient.utils.debug.FreezeWatchdog.sectionExit("renderer2d.end.render", endSection);
                                }
                            }
                        }
                    } catch (Exception e) {
                        System.err.println("[RealClient] Error in onRender: " + e.getMessage());
                    }
                } finally {
                    GlState.pop(snapshot);
                }
            } finally {
                realclient.utils.debug.FreezeWatchdog.sectionExit("render.frame", frameSection);
            }
        }
    }

    @EventInit
    public void onWorldChange(EventChangeWorld event) {
        if (configManager != null) {
            configManager.autoSave();
            System.out.println("[RealClient] Config auto-saved on world change");
        }
    }
}
