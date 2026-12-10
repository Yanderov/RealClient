package vesence;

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
import vesence.event.EventInit;
import vesence.event.EventManager;
import vesence.event.impl.EventChangeWorld;
import vesence.event.render.RenderEvent;
import vesence.module.api.GuiManager;
import vesence.module.api.ModuleManager;
import vesence.utils.rotation.ComponentManager;

import vesence.renderengine.GlContextManager;
import vesence.renderengine.providers.GlState;
import vesence.renderengine.providers.GlBackend;
import vesence.renderengine.render.Renderer2D;
import vesence.utils.cfg.ConfigManager;
import vesence.utils.proxy.ProxyConfig;
import vesence.utils.commands.CommandBootstrap;
import vesence.utils.commands.CommandHandler;
import vesence.utils.config.friend.FriendManager;
import vesence.utils.render.animation.util.AnimationSystem;

import vesence.utils.render.ResourceManager;
import vesence.utils.render.text.FontRegistry;
import vesence.utils.render.ttf.TtfStartupPreloader;
import vesence.ui.clickgui.GuiClient;
import vesence.utils.render.math.animation.anim2.Animation;
import vesence.utils.render.math.animation.anim.util.Animation2;
import vesence.utils.render.math.animation.anim2.Easing;

@Environment(EnvType.CLIENT)
@Initialize
@Native
@Getter
@Setter
public class Vesence implements ClientModInitializer {
    public static Vesence get;
    public ModuleManager manager;
    public final String name = "RealClient";
    public static Animation alpha = new Animation(Easing.EASE_OUT_SINE, 1500L);
    public static Animation2 animation = new Animation2();
    public static Animation2 alphaPC = new Animation2();
    public final String version = "v1";
    public final File root = resolveRootDirectory();
    public static final String rootRes = "vesence";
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
        // the launcher passes -Drealclient.root=<gameDirectory>. The old vesence.root property is
        // still honored for dev runs. No game directory known (bare dev launch): C:\RealClient.
        String override = System.getProperty("realclient.root", "").trim();
        if (!override.isEmpty()) return new File(override);
        String legacy = System.getProperty("vesence.root", "").trim();
        if (!legacy.isEmpty()) return new File(legacy);
        return new File("C:\\", "RealClient\\");
    }

    public static Renderer2D getRenderer() {
        return renderer2D;
    }

    @Initialize
    public void onInitializeClient() {
        get = this;
        vesence.utils.config.VesencePaths.migrateLegacyLayout();
        FontRegistry.preload();
        TtfStartupPreloader.register();
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents.CLIENT_STARTED.register(
                vesence.utils.debug.NarratorFreezeFix::apply);
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(
                client -> vesence.module.impl.visuals.Beautify.tickFont());
        if (Boolean.getBoolean("vesence.auditMixins") || Boolean.getBoolean("realclient.auditMixins")) {
            // developer check: load every mixin target now so a broken injection shows at startup, not mid-game
            net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents.CLIENT_STARTED.register(client -> {
                org.spongepowered.asm.mixin.MixinEnvironment.getCurrentEnvironment().audit();
                System.out.println("[RealClient] Mixin audit finished");
            });
        }
        // Onest Medium (the main menu font) for chat and all vanilla text; can be switched off in Resource Packs
        FabricLoader.getInstance().getModContainer("vesence").ifPresent(container ->
                net.fabricmc.fabric.api.resource.ResourceManagerHelper.registerBuiltinResourcePack(
                        net.minecraft.util.Identifier.of("vesence", "realclient_font"), container,
                        net.minecraft.text.Text.literal("RealClient Font"),
                        net.fabricmc.fabric.api.resource.ResourcePackActivationType.DEFAULT_ENABLED));

        if (FabricLoader.getInstance().isDevelopmentEnvironment()
                || Boolean.getBoolean("vesence.debug.watchdog") || Boolean.getBoolean("realclient.debug.watchdog")) {
            try {
                vesence.utils.debug.FreezeWatchdog.start();
            } catch (Throwable t) {
                System.err.println("[RealClient] Failed to start FreezeWatchdog: " + t.getMessage());
            }
        }

        vesence.module.impl.visuals.custompet.CustomPetRegistry.register();
        net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry.register(
                vesence.module.impl.visuals.custompet.CustomPetRegistry.CUSTOM_PET,
                vesence.module.impl.visuals.custompet.CustomPetRenderer::new);

        manager = new ModuleManager();
        manager.init();
        vesence.utils.debug.BooleanDescriptionHotReload.start(manager);

        vesence.hmi.LuaTestHMI.init();

        friendManager = new FriendManager();
        FriendManager.init();
        componentManager = new ComponentManager();
        componentManager.init();

        vesence.wonderful.runtime.WonderfulRuntime.bootstrap();

        configManager = new ConfigManager();
        vesence.ui.SettingsWindow.preload();

        ProxyConfig.load();
        guiManager = new GuiManager();
        guiManager.init();

        CommandBootstrap.initialize();
        CommandHandler.getInstance().initialize();
        EventManager.register(CommandHandler.getInstance());
        EventManager.register(vesence.utils.phobia.combat.ServerTickClock.INSTANCE);
        EventManager.register(vesence.utils.phobia.combat.SentSprintState.INSTANCE);
        EventManager.register(vesence.utils.phobia.automation.AutomationCoordinator.INSTANCE);
        vesence.utils.waypoint.WaypointManager.getInstance().load();
        EventManager.register(vesence.utils.waypoint.WaypointManager.getInstance());
        EventManager.register(vesence.utils.waypoint.EventWaypointStorage.getInstance());
        EventManager.register(vesence.utils.gps.GpsController.INSTANCE);
        // HandlerProcessor in Delta constructs these in this exact order.
        EventManager.register(vesence.module.impl.delta.assistant.DeltaInventoryHandler.INSTANCE);
        EventManager.register(new vesence.utils.swap.SwapManager.Ticker());
        EventManager.register(vesence.module.impl.delta.assistant.DeltaUseableHandler.INSTANCE);
        EventManager.register(vesence.module.impl.delta.assistant.DeltaStopHandler.INSTANCE);
        EventManager.register(vesence.module.impl.combat.newreleon.aura.deltacrit.DeltaCritPlayerTickBridge.INSTANCE);

        vesence.utils.party.PartyManager.getInstance().init();
        EventManager.register(vesence.utils.party.PartyManager.getInstance());
        GuiClient.registerEventHandlers();
        vesence.wui.client.ui.MenuPanel.registerRenderHook();
        vesence.ui.MainScreen.registerEventHandler();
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
                vesence.module.impl.misc.DiscordRCP rpc = manager.get(vesence.module.impl.misc.DiscordRCP.class);
                if (rpc != null && !rpc.enable) rpc.setState(true);
                configManager.saveConfig("default");
            }
            // modules hidden from the GUI (Hud, Custom Chat/Tab) cannot be switched back on by hand
            for (vesence.module.api.Module module : manager.module) {
                if (module.hiddenFromGui && module.defaultEnabled && !module.enable) module.setState(true);
            }
            vesence.module.impl.visuals.Hud hud = manager.get(vesence.module.impl.visuals.Hud.class);
            if (hud != null) {
                hud.loadPersistentState();
            }
        }

        vesence.module.impl.misc.DiscordRCP discordRpc = manager.get(vesence.module.impl.misc.DiscordRCP.class);
        if (discordRpc != null) {
            discordRpc.scheduleLaunchNotification();
        }

        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            vesence.remote.ClickGuiPresenceService.getInstance().announceClosed();
            if (configManager != null) {
                configManager.flushAutoSave();
            }
        }, "vesence-config-shutdown"));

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
        vesence.remote.RemoteClickGuiWorldRenderer.getInstance().reset();
        vesence.renderengine.MainFramebufferBridge.reset();
        vesence.renderengine.render.TorusReflectionRenderer.reset();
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

        vesence.utils.debug.FreezeWatchdog.beat("render");
        GlContextManager.onRenderFrame();
        if (modInitialized) {
            long frameSection = vesence.utils.debug.FreezeWatchdog.sectionEnter("render.frame");
            try {
                MinecraftClient client = MinecraftClient.getInstance();
                if (client == null || client.getWindow() == null) {
                    return;
                }

                renderFrameId++;
                vesence.renderengine.render.Renderer2D.nextBlurEpoch();
                AnimationSystem.getInstance().tickOnceForFrame(renderFrameId);
                ensureRendererInitialized();
                if (renderer2D != null
                        && !(client.currentScreen instanceof vesence.ui.clickgui.GuiClient)) {
                    vesence.remote.RemoteClickGuiWorldRenderer.getInstance()
                            .renderPending(client, renderer2D);
                }
                if (!vesence.ui.clickgui.GuiClient.needsRenderPass(client)) {
                    return;
                }

                int width = client.getWindow().getFramebufferWidth();
                int height = client.getWindow().getFramebufferHeight();
                if (width <= 0 || height <= 0) {
                    return;
                }

                GlState.Snapshot snapshot = GlState.push();
                try {
                    vesence.renderengine.MainFramebufferBridge.bind(client);
                    ensureRendererInitialized();
                    if (!initialized || renderer2D == null) {
                        return;
                    }

                    boolean rendererBegun = false;
                    try {
                        long beginSection = vesence.utils.debug.FreezeWatchdog.sectionEnter("renderer2d.begin.render");
                        try {
                            renderer2D.begin(width, height);
                        } finally {
                            vesence.utils.debug.FreezeWatchdog.sectionExit("renderer2d.begin.render", beginSection);
                        }
                        rendererBegun = true;
                        try {
                            EventManager.call(new RenderEvent(client, renderer2D, FontRegistry.SF_MEDIUM, width, height));
                        } finally {
                            if (rendererBegun) {
                                long endSection = vesence.utils.debug.FreezeWatchdog.sectionEnter("renderer2d.end.render");
                                try {
                                    renderer2D.end();
                                } finally {
                                    vesence.utils.debug.FreezeWatchdog.sectionExit("renderer2d.end.render", endSection);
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
                vesence.utils.debug.FreezeWatchdog.sectionExit("render.frame", frameSection);
            }
        }
    }

    @EventInit
    public void onWorldChange(EventChangeWorld event) {
        vesence.remote.ClickGuiPresenceService.getInstance().announceClosed();
        vesence.remote.RemoteClickGuiWorldRenderer.getInstance().reset();
        if (configManager != null) {
            configManager.autoSave();
            System.out.println("[RealClient] Config auto-saved on world change");
        }
    }
}
