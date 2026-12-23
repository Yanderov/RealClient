package realclient.ui;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.multiplayer.ConnectScreen;
import net.minecraft.client.gui.screen.world.WorldIcon;
import net.minecraft.client.input.CharInput;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.network.MultiplayerServerListPinger;
import net.minecraft.client.network.ServerAddress;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.client.option.ServerList;
import net.minecraft.client.texture.GlTexture;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.network.NetworkingBackend;
import net.minecraft.screen.ScreenTexts;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;
import realclient.RealClient;
import realclient.renderengine.MainFramebufferBridge;
import realclient.renderengine.providers.GlState;
import realclient.renderengine.render.Renderer2D;
import realclient.renderengine.render.pipeline.FrameBlurCache;
import realclient.utils.math.ScrollUtil;
import realclient.utils.proxy.ProxyConfig;
import realclient.utils.proxy.ProxyProfile;
import realclient.utils.proxy.ProxyTester;
import realclient.utils.render.BorderRadius;
import realclient.utils.render.ColorUtil;
import realclient.utils.render.MonoColor;
import realclient.utils.render.utils.ClipboardUtil;
import realclient.utils.render.math.animation.anim.util.Animation2;
import realclient.utils.render.math.animation.anim.util.Easings;
import realclient.utils.render.text.ColorFormat;
import realclient.utils.render.text.FontRegistry;
import java.util.ArrayList;
import java.util.List;

@Environment(EnvType.CLIENT)
public class MultiplayerScreen extends Screen {

    private static final float PAD = 40f;
    private static final float CARD_H = 72f;
    private static final float CARD_GAP = 10f;
    private static final float CORNER = 20f;
    private static final float INTRO_DURATION = 0.55f;
    private static final float INTRO_STAGGER = 0.07f;
    private static final float INTRO_Y_SLIDE = 26f;
    private static final int MENU_TEXT_GRAY = MonoColor.getColor(190, 193, 200, 225);
    private static final int MENU_TEXT_WHITE = MonoColor.getColor(255, 255, 255, 255);
    private static final int MENU_SHADOW = MonoColor.getColor(0, 0, 0, 48);

    private final Screen parent;
    private long introStartMillis = 0L;

    private boolean closing = false;
    private boolean closeVignetteFrameRendered = false;
    private long closeStartMillis = 0L;
    private static final float OUTRO_DURATION = 0.52f;
    private static final float VIGNETTE_REVEAL_DURATION = 0.52f;
    private static final String BG_VIDEO_RESOURCE = "assets/realclient/videos/menu";
    private static final Identifier MENU_BACKGROUND_TEXTURE = Identifier.of("realclient", "images/main_menu/background.png");

    private boolean russian = false;
    private VideoBackground videoBg;
    private long vignetteRevealStartMillis;

    private ServerList serverList;
    private final List<Entry> entries = new ArrayList<>();
    private final ScrollUtil scroll = new ScrollUtil();
    private final Animation2 emptyAnim = new Animation2();

    private MultiplayerServerListPinger pinger = new MultiplayerServerListPinger();
    private java.util.concurrent.ExecutorService pingPool = createPingPool();
    private static java.util.concurrent.ExecutorService createPingPool() {
        return java.util.concurrent.Executors.newFixedThreadPool(5, r -> {
                Thread t = new Thread(r, "RealClient Server Pinger");
                t.setDaemon(true);
                return t;
            });
    }
    private final java.util.List<java.util.concurrent.Future<?>> pingTasks =
            new java.util.concurrent.CopyOnWriteArrayList<>();
    private volatile int pingGeneration;
    private boolean connecting;
    private long nextFaviconRefreshMillis;

    private boolean mouseDown = false;

    private float listX, listY, listW, listH;
    private float cardX, cardW;
    private float addX, addY, addW, addH;
    private float backX, backY, backW, backH;
    private float refreshX, refreshY, refreshW, refreshH;
    private final Animation2 addHover = new Animation2();
    private final Animation2 backHover = new Animation2();
    private final Animation2 refreshHover = new Animation2();

    private boolean formOpen = false;
    private int editIndex = -1;
    private final Animation2 formAnim = new Animation2();
    private final StringBuilder nameInput = new StringBuilder();
    private final StringBuilder addrInput = new StringBuilder();
    private int focusedField = 0;
    private boolean selectAll = false;
    private long cursorStart = 0L;
    private float fNameX, fNameY, fNameW, fNameH;
    private float fAddrX, fAddrY, fAddrW, fAddrH;
    private float fSaveX, fSaveY, fSaveW, fSaveH;
    private float fCancelX, fCancelY, fCancelW, fCancelH;
    private final Animation2 saveHover = new Animation2();
    private final Animation2 cancelHover = new Animation2();

    private boolean proxyOpen = false;
    private boolean proxyEnabled = false;
    private boolean proxyTesting = false;
    private int proxyTestGeneration;
    private ProxyProfile.Type proxyType = ProxyProfile.Type.SOCKS5;
    private final Animation2 proxyAnim = new Animation2();
    private final StringBuilder proxyEndpoint = new StringBuilder();
    private final StringBuilder proxyUsername = new StringBuilder();
    private final StringBuilder proxyPassword = new StringBuilder();
    private int proxyFocusedField = 0;
    private String proxyStatus = "";
    private boolean proxyStatusGood = false;
    private float proxyX, proxyY, proxyW, proxyH;
    private float pEndpointX, pEndpointY, pEndpointW, pEndpointH;
    private float pUsernameX, pUsernameY, pUsernameW, pUsernameH;
    private float pPasswordX, pPasswordY, pPasswordW, pPasswordH;
    private float pEnabledX, pEnabledY, pEnabledW, pEnabledH;
    private float pSocks4X, pSocks4Y, pSocks5X, pSocks5Y, pTypeW, pTypeH;
    private float pTestX, pTestY, pTestW, pTestH;
    private float pSaveX, pSaveY, pSaveW, pSaveH;
    private float pCancelX, pCancelY, pCancelW, pCancelH;
    private final Animation2 proxyButtonHover = new Animation2();
    private final Animation2 proxyTestHover = new Animation2();
    private final Animation2 proxyApplyHover = new Animation2();
    private final Animation2 proxyCancelHover = new Animation2();

    private static class Entry {
        ServerInfo info;
        final Animation2 alpha = new Animation2();
        final Animation2 xAnim = new Animation2();
        final Animation2 hover = new Animation2();
        final Animation2 delHover = new Animation2();
        float displayY = 0;
        boolean removing = false;

        WorldIcon icon = null;
        byte[] faviconBytes = null;
        boolean faviconLoaded = false;

        Entry(ServerInfo info) { this.info = info; }
    }

    public MultiplayerScreen(Screen parent) {
        super(Text.literal("RealClient Multiplayer"));
        this.parent = parent;
    }

    public MultiplayerScreen setRussian(boolean russian) {
        this.russian = russian;
        return this;
    }

    @Override
    public void init() {
        super.init();
        MinecraftClient mc = MinecraftClient.getInstance();
        serverList = new ServerList(mc);
        serverList.loadFile();
        rebuildEntries();
        introStartMillis = 0L;
        if (videoBg == null) videoBg = VideoBackground.of(BG_VIDEO_RESOURCE);
        if (vignetteRevealStartMillis == 0L) vignetteRevealStartMillis = System.currentTimeMillis();
        cursorStart = System.currentTimeMillis();
        connecting = false;
        MainScreen.ensureMenuMusic();
        pingAll();
    }

    private void pingAll() {
        stopPinging();
        if (pingPool == null || pingPool.isShutdown()) pingPool = createPingPool();
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null) return;
        final int generation = pingGeneration;
        final MultiplayerServerListPinger generationPinger =
                pinger = new MultiplayerServerListPinger();
        final NetworkingBackend backend = NetworkingBackend.remote(
                client.options.shouldUseNativeTransport());

        for (Entry e : entries) {
            if (e.removing || e.info == null) continue;
            final ServerInfo info = e.info;
            info.setStatus(ServerInfo.Status.PINGING);
            info.label = ScreenTexts.EMPTY;
            info.playerCountLabel = ScreenTexts.EMPTY;
            info.playerListSummary = java.util.Collections.emptyList();

            java.util.concurrent.Future<?> task = pingPool.submit(() -> {
                try {
                    if (!isCurrentPing(generation)) return;
                    Runnable refreshIcon = () -> {
                        client.execute(() -> {
                            if (isCurrentPing(generation)) nextFaviconRefreshMillis = 0L;
                        });
                    };
                    Runnable saveIcon = () -> {
                        client.execute(() -> {
                            if (!isCurrentPing(generation)) return;
                            nextFaviconRefreshMillis = 0L;
                            try { if (serverList != null) serverList.saveFile(); } catch (Throwable ignored) {}
                        });
                    };
                    generationPinger.add(info, refreshIcon, saveIcon, backend);
                    if (!isCurrentPing(generation)) generationPinger.cancel();
                } catch (Throwable error) {
                    client.execute(() -> {
                        if (!isCurrentPing(generation)) return;
                        info.setStatus(ServerInfo.Status.UNREACHABLE);
                        info.label = Text.translatable("multiplayer.status.cannot_connect");
                        info.playerCountLabel = ScreenTexts.EMPTY;
                    });
                }
            });
            pingTasks.add(task);
        }
    }

    private boolean isCurrentPing(int generation) {
        MinecraftClient client = MinecraftClient.getInstance();
        return generation == pingGeneration && client != null && client.currentScreen == this;
    }

    private void stopPinging() {
        pingGeneration++;
        cancelPingTasks();
        MultiplayerServerListPinger activePinger = pinger;
        if (activePinger != null) {
            try { activePinger.cancel(); } catch (Throwable ignored) {}
        }
    }

    @Override
    public void tick() {
        super.tick();
        MultiplayerServerListPinger activePinger = pinger;
        if (activePinger != null) {
            try { activePinger.tick(); } catch (Throwable ignored) {}
        }
        pingTasks.removeIf(task -> task == null || task.isDone() || task.isCancelled());
        long now = System.currentTimeMillis();
        if (now >= nextFaviconRefreshMillis) {
            nextFaviconRefreshMillis = now + 250L;
            preloadFavicons();
        }

        if (closing && closeVignetteFrameRendered) {
            closing = false;
            closeVignetteFrameRendered = false;
            MinecraftClient mc = MinecraftClient.getInstance();
            if (parent instanceof MainScreen mainScreen) mainScreen.revealBackgroundFromVignette();
            if (mc != null && mc.currentScreen == this) mc.setScreen(parent);
        }
    }

    private void rebuildEntries() {
        entries.clear();
        for (int i = 0; i < serverList.size(); i++) {
            Entry e = new Entry(serverList.get(i));
            e.alpha.set(1.0);
            e.xAnim.set(0.0);
            e.displayY = i * (CARD_H + CARD_GAP);
            entries.add(e);
        }
    }

    private float introProgress(int order) {
        if (introStartMillis == 0L) return 1f;
        float elapsed = (System.currentTimeMillis() - introStartMillis) / 1000f;
        float local = (elapsed - order * INTRO_STAGGER) / INTRO_DURATION;
        if (local <= 0f) return 0f;
        if (local >= 1f) return 1f;
        return (float) Easings.CUBIC_OUT.ease(local);
    }

    private boolean splashFadeStarted(MinecraftClient mc) {
        net.minecraft.client.gui.screen.Overlay overlay = mc.getOverlay();
        if (overlay == null) return true;
        return false;
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float deltaTicks) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || mc.getWindow() == null || !RealClient.isModInitialized()) {
            context.fill(0, 0, this.width, this.height, 0xFF000000);
            return;
        }
        int width = mc.getWindow().getFramebufferWidth();
        int height = mc.getWindow().getFramebufferHeight();
        if (width <= 0 || height <= 0) return;

        GlState.Snapshot snapshot = GlState.push();
        try {
            MainFramebufferBridge.bind(mc);
            RealClient.ensureRendererInitialized();
            Renderer2D renderer = RealClient.getRenderer();
            if (renderer != null) {

                renderer.begin(width, height);
                try {
                    FrameBlurCache.invalidateSourceSnapshot();
                    renderRealClient(renderer, width, height, mc);
                } finally {
                    renderer.end();
                }
            }
        } catch (Exception e) {
            System.err.println("[RealClient] MultiplayerScreen render error: " + e.getMessage());
        } finally {
            GlState.pop(snapshot);
        }
    }

    private float mxFb, myFb;

    private void drawMenuBackground(Renderer2D renderer, Identifier textureId,
                                    float x, float y, float width, float height, boolean videoFrame) {
        if (videoFrame) {
            renderer.drawImage(textureId, x, y, width, height, -1, false, 0f);
        } else {
            renderer.drawImage(textureId, x, y, width, height);
        }
    }

    private void drawMenuShadow(Renderer2D renderer, float x, float y, float w, float h, float radius) {
        renderer.shadow(x, y, w, h, radius, 7f, 0.5f, MENU_SHADOW);
    }

    private void renderRealClient(Renderer2D r, int sw, int sh, MinecraftClient mc) {
        MainScreen.ensureMenuMusic();
        if (introStartMillis == 0L && splashFadeStarted(mc)) introStartMillis = System.currentTimeMillis();

        double[] gx = new double[1], gy = new double[1];
        GLFW.glfwGetCursorPos(mc.getWindow().getHandle(), gx, gy);
        mxFb = (float) (gx[0] * ((double) sw / mc.getWindow().getWidth()));
        myFb = (float) (gy[0] * ((double) sh / mc.getWindow().getHeight()));

        r.rect(0, 0, sw, sh, 0, MonoColor.getColor(0, 0, 0, 255));
        Identifier videoFrame = null;
        if (videoBg != null) {
            try {
                videoFrame = videoBg.currentFrameId();
            } catch (Throwable ignored) {
            }
        }
        if (videoFrame != null && videoBg.getWidth() > 0 && videoBg.getHeight() > 0) {
            drawMenuBackground(r, videoFrame, 0, 0, sw, sh, true);
        } else {
            drawMenuBackground(r, MENU_BACKGROUND_TEXTURE,
                    0, 0, sw, sh, false);
        }

        float vignette = MenuVignette.BASE_AMOUNT;
        if (vignetteRevealStartMillis != 0L) {
            float progress = (System.currentTimeMillis() - vignetteRevealStartMillis) / 1000f / VIGNETTE_REVEAL_DURATION;
            vignette = Math.max(vignette, 1f - MenuVignette.smooth(progress));
            if (progress >= 1f) vignetteRevealStartMillis = 0L;
        }
        float outro = 1f;
        if (closing) {
            float e = (System.currentTimeMillis() - closeStartMillis) / 1000f / OUTRO_DURATION;
            outro = 1f - MenuVignette.smooth(e);
            vignette = Math.max(vignette, MenuVignette.smooth(e));
        }
        MenuVignette.draw(r, sw, sh, vignette);
        if (closing && vignette >= 0.999f) closeVignetteFrameRendered = true;
        r.pushAlpha(outro);

        float titleP = introProgress(0);
        float titleYOff = (1f - titleP) * INTRO_Y_SLIDE;
        r.pushAlpha(titleP);
        r.text(FontRegistry.SF_SEMI, PAD, 70 + titleYOff, 75, t("Multiplayer", "MultiPlayer"),
                new int[]{MonoColor.getColor(255, 255), MonoColor.getColor(255,211,251,255)}, 0, -1.5f);
        r.text(FontRegistry.SF_SEMI, PAD, 110 + titleYOff, 50, t("Select a server to connect to.", "Choose a server to connect."),
                MonoColor.getColor(255,174,247, 180), -1.2f);
        r.popAlpha();

        renderProxyButton(r, sw);

        listX = PAD;
        listY = 150;
        listW = sw - PAD * 2;
        listH = sh - listY - 80;

        renderList(r);
        renderBottomBar(r, sw, sh);
        if (formAnim.get() > 0.001 || formOpen) renderForm(r, sw, sh);
        if (proxyAnim.get() > 0.001 || proxyOpen) renderProxyForm(r, sw, sh);

        r.popAlpha();
    }

    private String t(String ru, String eng) { return russian ? ru : eng; }

    private boolean modalOpen() { return formOpen || proxyOpen; }

    private void renderProxyButton(Renderer2D r, int sw) {

        proxyW = 250; proxyH = 55; proxyX = sw - PAD - proxyW; proxyY = 42;
        boolean proxyConnected = ProxyConfig.activeProfile() != null;
        boolean hovered = !modalOpen() && inside(mxFb, myFb, proxyX, proxyY, proxyW, proxyH);
        proxyButtonHover.update();
        proxyButtonHover.run(hovered ? 1.0 : 0.0, 0.18, Easings.CUBIC_OUT);
        float h = (float) proxyButtonHover.get();
        int buttonColor = proxyConnected
                ? ColorUtil.overCol(ColorUtil.getColor(38, 160, 88, 225), ColorUtil.getColor(55, 195, 110, 245), h)
                : ColorUtil.overCol(ColorUtil.getColor(190, 48, 60, 225), ColorUtil.getColor(225, 65, 78, 245), h);
        String status = proxyConnected
                ? t("Connected", "Connected")
                : t("Disabled", "Disabled");
        drawMenuShadow(r, proxyX, proxyY, proxyW, proxyH, 35);
        r.blurSquircle(proxyX, proxyY, proxyW, proxyH, 15, 7, BorderRadius.all(35), 1f);
        r.drawSquircle(proxyX, proxyY, proxyW, proxyH, 7, BorderRadius.all(35), buttonColor);
        r.textCenter(FontRegistry.SF_SEMI, proxyX + proxyW / 2f, proxyY + proxyH / 2f + 6, 27,
                "Proxy: " + status, MENU_TEXT_WHITE);
    }

    private int statusColor(ServerInfo info) {
        if (info == null) return ColorUtil.getColor(150, 150, 165, 255);
        ServerInfo.Status s = info.getStatus();
        if (s == ServerInfo.Status.SUCCESSFUL) return ColorUtil.getColor(120, 230, 140, 255);
        if (s == ServerInfo.Status.PINGING || s == ServerInfo.Status.INITIAL) return ColorUtil.getColor(255, 200, 100, 255);
        return ColorUtil.getColor(235, 80, 90, 255);
    }

    private void preloadFavicons() {
        MinecraftClient mc = MinecraftClient.getInstance();
        for (Entry e : entries) {
            if (e.removing) continue;
            byte[] bytes = null;
            try { bytes = e.info.getFavicon(); } catch (Throwable ignored) {}
            if (bytes != null && bytes.length > 0) {
                if (!e.faviconLoaded || e.faviconBytes == null || !java.util.Arrays.equals(bytes, e.faviconBytes)) {
                    try {
                        if (e.icon == null) {
                            e.icon = WorldIcon.forServer(mc.getTextureManager(), e.info.address == null ? e.info.name : e.info.address);
                        }
                        NativeImage img = NativeImage.read(bytes);
                        e.icon.load(img);
                        e.faviconBytes = bytes;
                        e.faviconLoaded = true;
                    } catch (Throwable t) {
                        e.faviconLoaded = false;
                    }
                }
            } else {
                if (e.icon != null) { try { e.icon.destroy(); } catch (Throwable ignored) {} e.icon = null; }
                e.faviconLoaded = false;
                e.faviconBytes = null;
            }
        }
    }

    private int resolveFavicon(Entry e) {
        if (!e.faviconLoaded || e.icon == null) return 0;
        try {
            Identifier id = e.icon.getTextureId();
            var tex = MinecraftClient.getInstance().getTextureManager().getTexture(id);
            if (tex != null) {
                var view = tex.getGlTextureView();
                if (view != null && view.texture() instanceof GlTexture glTex) {
                    int gl = glTex.getGlId();
                    if (gl > 0) return gl;
                }
            }
        } catch (Throwable ignored) {}
        return 0;
    }

    private void renderList(Renderer2D r) {
        entries.removeIf(e -> e.removing && (float) e.alpha.get() < 0.01f);

        float totalH = entries.size() * (CARD_H + CARD_GAP) + 15;
        scroll.setMax(totalH, listH);
        scroll.setEnabled(totalH > listH);
        scroll.update();
        float sOff = scroll.getScroll();

        cardW = Math.min(listW, 640f);
        cardX = listX + (listW - cardW) / 2f;

        emptyAnim.update();
        emptyAnim.run(entries.isEmpty() ? 1.0 : 0.0, 0.35, Easings.CUBIC_OUT);
        float emptyA = (float) emptyAnim.get();
        if (emptyA > 0.01f) {
            r.pushAlpha(emptyA);
            r.textCenter(FontRegistry.SF_SEMI, listX + listW / 2f, listY + listH / 2f - 65, 55,
                    ColorFormat.color(255, 255, 255) + t("No servers found.\nAdd the first one.", "No servers were found.\nAdd your first one."),
                    new int[]{MonoColor.getColor(255,174, 247), MonoColor.getColor(255,174, 247, 120)});
            r.popAlpha();
        }

        r.pushClipRect(listX, listY, listW, listH - 25);
        r.getTransformStack().pushTranslation(0f, sOff);

        for (int i = 0; i < entries.size(); i++) {
            Entry e = entries.get(i);
            e.alpha.update();
            e.xAnim.update();
            float targetY = listY + i * (CARD_H + CARD_GAP);
            e.displayY += (targetY - e.displayY) * 0.2f;
            float eY = e.displayY;
            float ea = Math.max(0, Math.min(1, (float) e.alpha.get()));
            if (ea < 0.01f) continue;
            float introP = introProgress(2 + i);
            ea *= introP;
            float xOff = (float) e.xAnim.get();
            float introYOff = (1f - introP) * INTRO_Y_SLIDE;

            boolean hover = !formOpen && mxFb >= cardX && mxFb <= cardX + cardW && myFb >= eY + sOff && myFb <= eY + sOff + CARD_H;
            e.hover.update();
            e.hover.run(hover ? 1.0 : 0.0, 0.2, Easings.CUBIC_OUT);
            float blend = (float) e.hover.get();

            r.pushAlpha(ea);
            r.getTransformStack().pushTranslation(xOff, introYOff);

            int cardBg = ColorUtil.overCol(MonoColor.getColor(0, 0, 0, 145), MonoColor.getColor(255,174, 247, 74), blend * 0.5f);
            drawMenuShadow(r, cardX, eY, cardW, CARD_H, 35);
            r.blurSquircle(cardX, eY, cardW, CARD_H, 15, 7, BorderRadius.all(35), 1f);
            r.drawSquircle(cardX, eY, cardW, CARD_H, 7, BorderRadius.all(35), cardBg);

            float icoS = CARD_H - 20;
            float icoX = cardX + 12;
            float icoY = eY + 10;
            int favTex = resolveFavicon(e);
            if (favTex > 0) {
                r.drawRgbaTextureWithUVRounded(favTex, icoX, icoY, icoS, icoS, 0f, 0f, 1f, 1f, 5);
            } else {

                r.textCenter(FontRegistry.REALCLIENT, icoX + icoS / 2f, icoY + icoS / 2f + 9, 45, "X", MonoColor.getColor(255, 125, 125, 220));
            }

            float dotR = 4.5f;

            float txX = icoX + icoS + 14;
            String serverName = e.info.name == null ? "" : e.info.name;
            String serverAddress = e.info.address == null ? "" : e.info.address;
            r.text(FontRegistry.SF_SEMI, txX, eY + 35, 37, serverName,
                    ColorUtil.overCol(MENU_TEXT_GRAY, MENU_TEXT_WHITE, blend), -0.5f);
            r.text(FontRegistry.SF_MEDIUM, txX, eY + 55, 32, serverAddress,
                    ColorUtil.overCol(MonoColor.getColor(160, 164, 172, 205), MENU_TEXT_WHITE, blend), -0.5f);

            String motd = e.info.label != null ? e.info.label.getString() : "";
            if (motd.isEmpty() && e.info.getStatus() == ServerInfo.Status.PINGING) motd = t("Ping...", "Pinging...");
            String players = e.info.playerCountLabel != null ? e.info.playerCountLabel.getString() : "";
            float delS = 45;
            float delX = cardX + cardW - delS - 13;
            if (!players.isEmpty()) {
                r.textRight(FontRegistry.SF_MEDIUM, delX - 19, eY + 43, 33, players, ColorUtil.overCol(MonoColor.getColor(255, 255, 255, 125), -1, blend));
            }

            float delY = eY + (CARD_H - delS) / 2f;
            boolean delHov = !formOpen && mxFb >= delX && mxFb <= delX + delS && myFb >= delY + sOff && myFb <= delY + sOff + delS;
            e.delHover.update();
            e.delHover.run(delHov ? 1.0 : 0.0, 0.18, Easings.CUBIC_OUT);
            float dhT = (float) e.delHover.get();
            int delBg = ColorUtil.overCol(MonoColor.getColor(150, 45, 55, 45), MonoColor.getColor(195, 55, 65, 220), dhT);
            int delOut = ColorUtil.overCol(MonoColor.getColor(150, 45, 55, 65), MonoColor.getColor(195, 55, 65, 255), dhT);
            drawMenuShadow(r, delX, delY, delS, delS, 12);
            r.rect(delX, delY, delS, delS, 12, delBg);
            r.rectOutline(delX, delY, delS, delS, 12, delOut, 1);
            r.textCenter(FontRegistry.REALCLIENT, delX + delS / 2f + 0.5f, delY + delS / 2f + 5, 24, "X",
                    ColorUtil.overCol(MENU_TEXT_GRAY, MENU_TEXT_WHITE, dhT));

            r.popTransform();
            r.popAlpha();
        }

        r.getTransformStack().pop();
        r.popClipRect();

    }

    private void renderBottomBar(Renderer2D r, int sw, int sh) {
        float by = sh - 90;
        float bh = 55;

        addW = 250; addH = bh; addX = sw - PAD - addW; addY = by;
        backW = 250; backH = bh; backX = PAD; backY = by;

        float addP = introProgress(1);
        boolean addHov = !formOpen && mxFb >= addX && mxFb <= addX + addW && myFb >= addY && myFb <= addY + addH;
        addHover.update();
        addHover.run(addHov ? 1.0 : 0.0, 0.2, Easings.CUBIC_OUT);
        float aT = (float) addHover.get();
        r.pushAlpha(addP);
        drawMenuShadow(r, addX, addY + (1f-addP)*INTRO_Y_SLIDE, addW, addH, 35);
        r.blurSquircle(addX, addY + (1f-addP)*INTRO_Y_SLIDE, addW, addH, 15, 7, BorderRadius.all(35), 1f);
        r.drawSquircle(addX, addY + (1f-addP)*INTRO_Y_SLIDE, addW, addH, 7, BorderRadius.all(35), MonoColor.getColor(0,0,0,145));
        r.drawSquircleGradient(addX, addY + (1f-addP)*INTRO_Y_SLIDE, addW, addH, 7, BorderRadius.all(18), 0,0,
                ColorUtil.overCol(MonoColor.getColor(124,176,255,0), MonoColor.getColor(255,174, 247,90), aT), ColorUtil.overCol(MonoColor.getColor(124,176,255,0), MonoColor.getColor(255,174, 247,90), aT));
        r.textCenter(FontRegistry.SF_SEMI, addX + addW/2f, addY + (1f-addP)*INTRO_Y_SLIDE + addH/2f + 7, 35,
                t("Add server", "Add Server"), ColorUtil.overCol(MENU_TEXT_GRAY, MENU_TEXT_WHITE, aT));
        r.popAlpha();

        float backP = introProgress(1);
        boolean backHov = !formOpen && mxFb >= backX && mxFb <= backX + backW && myFb >= backY && myFb <= backY + backH;
        backHover.update();
        backHover.run(backHov ? 1.0 : 0.0, 0.2, Easings.CUBIC_OUT);
        float bT = (float) backHover.get();
        r.pushAlpha(backP);
        drawMenuShadow(r, backX, backY + (1f-backP)*INTRO_Y_SLIDE, backW, backH, 35);
        r.blurSquircle(backX, backY + (1f-backP)*INTRO_Y_SLIDE, backW, backH, 15, 7, BorderRadius.all(35), 1f);
        r.drawSquircle(backX, backY + (1f-backP)*INTRO_Y_SLIDE, backW, backH, 7, BorderRadius.all(35), MonoColor.getColor(0,0,0,145));
        r.drawSquircleGradient(backX, backY + (1f-backP)*INTRO_Y_SLIDE, backW, backH, 7, BorderRadius.all(18), 0,0,
                ColorUtil.overCol(MonoColor.getColor(255,174,247,0), MonoColor.getColor(255,125,125,75), bT), ColorUtil.overCol(MonoColor.getColor(255,125,125,0), MonoColor.getColor(255,125,125,75), bT));
        r.textCenter(FontRegistry.SF_SEMI, backX + backW/2f, backY + (1f-backP)*INTRO_Y_SLIDE + backH/2f + 7, 35,
                t("Back", "Back"), ColorUtil.overCol(MENU_TEXT_GRAY, MENU_TEXT_WHITE, bT));
        r.popAlpha();

        refreshW = 250; refreshH = bh; refreshX = (sw - refreshW) / 2f; refreshY = by;
        float refP = introProgress(1);
        boolean refHov = !formOpen && mxFb >= refreshX && mxFb <= refreshX + refreshW && myFb >= refreshY && myFb <= refreshY + refreshH;
        refreshHover.update();
        refreshHover.run(refHov ? 1.0 : 0.0, 0.2, Easings.CUBIC_OUT);
        float rT = (float) refreshHover.get();
        float refYOff = (1f-refP)*INTRO_Y_SLIDE;
        r.pushAlpha(refP);
        drawMenuShadow(r, refreshX, refreshY + refYOff, refreshW, refreshH, 35);
        r.blurSquircle(refreshX, refreshY + refYOff, refreshW, refreshH, 15, 7, BorderRadius.all(35), 1f);
        r.drawSquircle(refreshX, refreshY + refYOff, refreshW, refreshH, 7, BorderRadius.all(35), MonoColor.getColor(0,0,0,145));
        r.drawSquircleGradient(refreshX, refreshY + refYOff, refreshW, refreshH, 7, BorderRadius.all(18), 0,0,
                ColorUtil.overCol(MonoColor.getColor(150,235,170,0), MonoColor.getColor(150,235,170,80), rT), ColorUtil.overCol(MonoColor.getColor(150,235,170,0), MonoColor.getColor(150,235,170,80), rT));
        r.textCenter(FontRegistry.SF_SEMI, refreshX + refreshW/2f, refreshY + refYOff + refreshH/2f + 7, 35,
                t("Refresh", "Refresh"), ColorUtil.overCol(MENU_TEXT_GRAY, MENU_TEXT_WHITE, rT));
        r.popAlpha();
    }

    private void renderForm(Renderer2D r, int sw, int sh) {
        formAnim.update();
        formAnim.run(formOpen ? 1.0 : 0.0, 0.2, Easings.SINE_OUT, true);
        float a = (float) formAnim.get();
        if (a < 0.001f) return;

        r.pushAlpha(a);

        float fw = 460, fh = 244;
        float fx = (sw - fw) / 2f;
        float fy = (sh - fh) / 2f;

        drawMenuShadow(r, fx, fy, fw, fh, 50);
        r.blurSquircle(fx, fy, fw, fh, 18, 7, BorderRadius.all(50), 1f);
        r.drawSquircle(fx, fy, fw, fh, 7, BorderRadius.all(50), MonoColor.getColor(0, 0, 0, 125));

        r.text(FontRegistry.SF_SEMI, fx + 25, fy + 46, 47,
                editIndex >= 0 ? t("Edit server", "Edit Server") : t("Add server", "Add Server"),
                new int[]{MonoColor.getColor(255, 255), MonoColor.getColor(255,211,251,255)}, 0, -1f);

        fNameX = fx + 24; fNameY = fy + 70; fNameW = fw - 48; fNameH = 42;
        r.rect(fNameX, fNameY, fNameW, fNameH, 10,
                MonoColor.getColor(255, 255, 255, focusedField == 1 ? 22 : 12));
        r.rectOutline(fNameX, fNameY, fNameW, fNameH, 10,
                MonoColor.getColor(255, 255, 255, focusedField == 1 ? 22 : 12), 1);
        drawField(r, fNameX + 14, fNameY + fNameH / 2f + 7, nameInput.toString(), t("Server name", "Server name"), focusedField == 1);

        fAddrX = fx + 24; fAddrY = fy + 124; fAddrW = fw - 48; fAddrH = 42;
        r.rect(fAddrX, fAddrY, fAddrW, fAddrH, 10,
                MonoColor.getColor(255, 255, 255, focusedField == 2 ? 22 : 12));
        r.rectOutline(fAddrX, fAddrY, fAddrW, fAddrH, 10,
                MonoColor.getColor(255, 255, 255, focusedField == 2 ? 22 : 12), 1);
        drawField(r, fAddrX + 14, fAddrY + fAddrH / 2f + 7, addrInput.toString(), t("Address (ip or domain)", "Address (ip or domain)"), focusedField == 2);

        float bw = (fw - 48 - 12) / 2f;
        fSaveX = fx + 24; fSaveY = fy + fh - 60; fSaveW = bw; fSaveH = 42;
        fCancelX = fSaveX + bw + 12; fCancelY = fSaveY; fCancelW = bw; fCancelH = 42;

        boolean saveHov = mxFb >= fSaveX && mxFb <= fSaveX + fSaveW && myFb >= fSaveY && myFb <= fSaveY + fSaveH;
        saveHover.update(); saveHover.run(saveHov ? 1.0 : 0.0, 0.18, Easings.CUBIC_OUT);
        float sT = (float) saveHover.get();
        r.rect(fSaveX, fSaveY, fSaveW, fSaveH, 10,
                ColorUtil.overCol(MonoColor.getColor(124,176,255,40), MonoColor.getColor(124,176,255,110), sT));
        r.rectOutline(fSaveX, fSaveY, fSaveW, fSaveH, 10,
                ColorUtil.overCol(MonoColor.getColor(124,176,255,55), MonoColor.getColor(124,176,255,125), sT), 1);
        int saveTextColor = ColorUtil.overCol(MENU_TEXT_GRAY, MENU_TEXT_WHITE, sT);
        r.text(FontRegistry.SF_SEMI, fSaveX + 14, fSaveY + fSaveH/2f + 7, 29,
                t("Save", "Save"), saveTextColor);
        r.textRight(FontRegistry.REALCLIENT, fSaveX + fSaveW - 14, fSaveY + fSaveH/2f + 6, 26,
                "Y", saveTextColor);

        boolean cancelHov = mxFb >= fCancelX && mxFb <= fCancelX + fCancelW && myFb >= fCancelY && myFb <= fCancelY + fCancelH;
        cancelHover.update(); cancelHover.run(cancelHov ? 1.0 : 0.0, 0.18, Easings.CUBIC_OUT);
        float cT = (float) cancelHover.get();
        r.rect(fCancelX, fCancelY, fCancelW, fCancelH, 10,
                ColorUtil.overCol(MonoColor.getColor(255,125,125,60), MonoColor.getColor(255,125,125,115), cT));
        r.rectOutline(fCancelX, fCancelY, fCancelW, fCancelH, 10,
                ColorUtil.overCol(MonoColor.getColor(255,125,125,75), MonoColor.getColor(255,125,125,175), cT), 1);
        int cancelTextColor = ColorUtil.overCol(MENU_TEXT_GRAY, MENU_TEXT_WHITE, cT);
        r.text(FontRegistry.SF_SEMI, fCancelX + 14, fCancelY + fCancelH/2f + 7, 29,
                t("Cancel", "Cancel"), cancelTextColor);
        r.textRight(FontRegistry.REALCLIENT, fCancelX + fCancelW - 14, fCancelY + fCancelH/2f + 6, 26,
                "X", cancelTextColor);
        r.popAlpha();
    }

    private void renderProxyForm(Renderer2D r, int sw, int sh) {
        proxyAnim.update();
        proxyAnim.run(proxyOpen ? 1.0 : 0.0, 0.2, Easings.SINE_OUT, true);
        float alpha = (float) proxyAnim.get();
        if (alpha < 0.001f) return;
        r.pushAlpha(alpha);

        float fw = 540, fh = 420;
        float fx = (sw - fw) / 2f, fy = (sh - fh) / 2f;
        drawMenuShadow(r, fx, fy, fw, fh, 50);
        r.blurSquircle(fx, fy, fw, fh, 18, 7, BorderRadius.all(50), 1f);

        r.drawSquircle(fx, fy, fw, fh, 7, BorderRadius.all(50), MonoColor.getColor(0, 0, 0, 145));
        r.text(FontRegistry.SF_SEMI, fx + 25, fy + 43, 47, "Proxy",
                new int[]{MonoColor.getColor(255, 255, 255, 255), MonoColor.getColor(145, 205, 255, 255)}, 0, -1f);
        r.text(FontRegistry.SF_MEDIUM, fx + 25, fy + 65, 25,
                t("Settings apply to new connections", "Settings apply to new connections"),
                MonoColor.getColor(185, 200, 225, 185), -0.4f);

        pEnabledX = fx + 25; pEnabledY = fy + 84; pEnabledW = 160; pEnabledH = 34;
        drawProxySelector(r, pEnabledX, pEnabledY, pEnabledW, pEnabledH,
                proxyEnabled ? t("Enabled", "Enabled") : t("Disabled", "Disabled"), proxyEnabled);

        pTypeW = 112; pTypeH = 34; pSocks4X = fx + fw - 25 - pTypeW * 2 - 8; pSocks4Y = pEnabledY;
        pSocks5X = pSocks4X + pTypeW + 8; pSocks5Y = pEnabledY;
        drawProxyTypeButton(r, pSocks4X, pSocks4Y, "SOCKS4", proxyType == ProxyProfile.Type.SOCKS4);
        drawProxyTypeButton(r, pSocks5X, pSocks5Y, "SOCKS5", proxyType == ProxyProfile.Type.SOCKS5);

        pEndpointX = fx + 25; pEndpointY = fy + 132; pEndpointW = fw - 50; pEndpointH = 40;
        pUsernameX = fx + 25; pUsernameY = fy + 181; pUsernameW = fw - 50; pUsernameH = 40;
        pPasswordX = fx + 25; pPasswordY = fy + 230; pPasswordW = fw - 50; pPasswordH = 40;
        drawProxyInput(r, pEndpointX, pEndpointY, pEndpointW, pEndpointH, proxyEndpoint.toString(),
                t("Proxy IP:port", "Proxy IP:port"), proxyFocusedField == 1, false);
        drawProxyInput(r, pUsernameX, pUsernameY, pUsernameW, pUsernameH, proxyUsername.toString(),
                t("Login (optional)", "Username (optional)"), proxyFocusedField == 2, false);
        drawProxyInput(r, pPasswordX, pPasswordY, pPasswordW, pPasswordH, proxyPassword.toString(),
                t("Password (optional)", "Password (optional)"), proxyFocusedField == 3, true);

        float buttonGap = 9, buttonW = (fw - 50 - buttonGap * 2) / 3f;
        pTestX = fx + 25; pTestY = fy + fh - 79; pTestW = buttonW; pTestH = 42;
        pSaveX = pTestX + buttonW + buttonGap; pSaveY = pTestY; pSaveW = buttonW; pSaveH = 42;
        pCancelX = pSaveX + buttonW + buttonGap; pCancelY = pTestY; pCancelW = buttonW; pCancelH = 42;
        proxyTestHover.update(); proxyTestHover.run(inside(mxFb, myFb, pTestX, pTestY, pTestW, pTestH) ? 1.0 : 0.0, 0.18, Easings.CUBIC_OUT);
        proxyApplyHover.update(); proxyApplyHover.run(inside(mxFb, myFb, pSaveX, pSaveY, pSaveW, pSaveH) ? 1.0 : 0.0, 0.18, Easings.CUBIC_OUT);
        proxyCancelHover.update(); proxyCancelHover.run(inside(mxFb, myFb, pCancelX, pCancelY, pCancelW, pCancelH) ? 1.0 : 0.0, 0.18, Easings.CUBIC_OUT);
        drawProxyAction(r, pTestX, pTestY, pTestW, pTestH, proxyTesting ? t("Checking...", "Testing...") : t("Check", "Test"), MonoColor.getColor(100, 165, 255, 255), (float) proxyTestHover.get());
        drawProxyAction(r, pSaveX, pSaveY, pSaveW, pSaveH, t("Apply", "Apply"), MonoColor.getColor(105, 235, 165, 255), (float) proxyApplyHover.get());
        drawProxyAction(r, pCancelX, pCancelY, pCancelW, pCancelH, t("Cancel", "Cancel"), MonoColor.getColor(255, 125, 135, 255), (float) proxyCancelHover.get());
        if (!proxyStatus.isEmpty()) {
            r.textCenter(FontRegistry.SF_MEDIUM, fx + fw / 2f, pTestY - 11, 23, proxyStatus,
                    proxyStatusGood ? ColorUtil.getColor(115, 235, 155, 255) : ColorUtil.getColor(255, 145, 155, 255));
        }
        r.popAlpha();
    }

    private void drawProxyTypeButton(Renderer2D r, float x, float y, String label, boolean selected) {
        drawProxySelector(r, x, y, pTypeW, pTypeH, label, selected);
    }

    private void drawProxySelector(Renderer2D r, float x, float y, float w, float h, String label, boolean selected) {
        boolean hovered = inside(mxFb, myFb, x, y, w, h);
        r.rect(x, y, w, h, 10, selected ? MonoColor.getColor(60, 130, 230, 105) : MonoColor.getColor(255, 255, 255, 13));
        r.rectOutline(x, y, w, h, 10, MonoColor.getColor(150, 205, 255, selected ? 145 : 42), 1);
        r.textCenter(FontRegistry.SF_SEMI, x + w / 2f, y + 22, 24, label,
                selected ? MonoColor.getColor(220, 238, 255, 255)
                        : ColorUtil.overCol(MENU_TEXT_GRAY, MENU_TEXT_WHITE, hovered ? 1f : 0f));
    }

    private void drawProxyInput(Renderer2D r, float x, float y, float w, float h, String value, String hint, boolean focused, boolean password) {
        r.rect(x, y, w, h, 10, MonoColor.getColor(255, 255, 255, focused ? 22 : 12));
        r.rectOutline(x, y, w, h, 10, MonoColor.getColor(150, 205, 255, focused ? 120 : 32), 1);
        String shown = password && !value.isEmpty() ? "•".repeat(value.length()) : value;
        drawField(r, x + 13, y + h / 2f + 7, shown, hint, focused);
    }

    private void drawProxyFieldText(Renderer2D r, float x, float baselineY, String text, String placeholder, boolean focused) {
        boolean blink = ((System.currentTimeMillis() - cursorStart) / 500) % 2 == 0;
        if (text.isEmpty() && !focused) {
            r.text(FontRegistry.MONTSERRAT, x, baselineY, 27, placeholder, MonoColor.getColor(255, 255, 255, 105));
        } else {
            r.text(FontRegistry.MONTSERRAT, x, baselineY, 27, focused && blink ? text + "|" : text,
                    MonoColor.getColor(255, 255, 255, 205));
        }
    }

    private void drawProxyAction(Renderer2D r, float x, float y, float w, float h, String label, int accent, float hover) {
        r.rect(x, y, w, h, 10, ColorUtil.overCol(ColorUtil.replAlpha(accent, 42), ColorUtil.replAlpha(accent, 118), hover));
        r.rectOutline(x, y, w, h, 10, ColorUtil.overCol(ColorUtil.replAlpha(accent, 68), ColorUtil.replAlpha(accent, 175), hover), 1);
        r.textCenter(FontRegistry.SF_SEMI, x + w / 2f, y + h / 2f + 7, 25, label,
                ColorUtil.overCol(MENU_TEXT_GRAY, MENU_TEXT_WHITE, hover));
    }

    private void drawField(Renderer2D r, float x, float baselineY, String text, String placeholder, boolean focused) {
        boolean blink = ((System.currentTimeMillis() - cursorStart) / 500) % 2 == 0;
        if (text.isEmpty() && !focused) {
            r.text(FontRegistry.SF_MEDIUM, x, baselineY, 29, placeholder, MonoColor.getColor(130, 130, 145, 200));
        } else {
            r.text(FontRegistry.SF_MEDIUM, x, baselineY, 29, focused && blink ? text + "|" : text, MonoColor.getColor(235, 235, 240, 255));
        }
    }

    @Override
    public boolean mouseClicked(net.minecraft.client.gui.Click click, boolean bl) {
        int button = click.button();
        boolean left = button == GLFW.GLFW_MOUSE_BUTTON_LEFT;
        boolean right = button == GLFW.GLFW_MOUSE_BUTTON_RIGHT;
        if (!left && !right) return super.mouseClicked(click, bl);
        MinecraftClient mc = MinecraftClient.getInstance();
        double scale = (double) mc.getWindow().getFramebufferWidth() / mc.getWindow().getScaledWidth();
        float mx = (float) (click.x() * scale);
        float my = (float) (click.y() * scale);
        mouseDown = left;

        if (proxyOpen) {
            if (!left) return true;
            if (inside(mx, my, pEnabledX, pEnabledY, pEnabledW, pEnabledH)) { proxyEnabled = !proxyEnabled; clearProxyStatus(); return true; }
            if (inside(mx, my, pSocks4X, pSocks4Y, pTypeW, pTypeH)) { proxyType = ProxyProfile.Type.SOCKS4; clearProxyStatus(); return true; }
            if (inside(mx, my, pSocks5X, pSocks5Y, pTypeW, pTypeH)) { proxyType = ProxyProfile.Type.SOCKS5; clearProxyStatus(); return true; }
            if (inside(mx, my, pEndpointX, pEndpointY, pEndpointW, pEndpointH)) { focusProxy(1); return true; }
            if (inside(mx, my, pUsernameX, pUsernameY, pUsernameW, pUsernameH)) { focusProxy(2); return true; }
            if (inside(mx, my, pPasswordX, pPasswordY, pPasswordW, pPasswordH)) { focusProxy(3); return true; }
            if (inside(mx, my, pTestX, pTestY, pTestW, pTestH)) { testProxy(); return true; }
            if (inside(mx, my, pSaveX, pSaveY, pSaveW, pSaveH)) { saveProxy(); return true; }
            if (inside(mx, my, pCancelX, pCancelY, pCancelW, pCancelH)) { closeProxy(); return true; }
            return true;
        }

        if (formOpen) {
            if (!left) return true;
            if (inside(mx, my, fNameX, fNameY, fNameW, fNameH)) { focusedField = 1; selectAll = false; cursorStart = System.currentTimeMillis(); return true; }
            if (inside(mx, my, fAddrX, fAddrY, fAddrW, fAddrH)) { focusedField = 2; selectAll = false; cursorStart = System.currentTimeMillis(); return true; }
            if (inside(mx, my, fSaveX, fSaveY, fSaveW, fSaveH)) { saveForm(); return true; }
            if (inside(mx, my, fCancelX, fCancelY, fCancelW, fCancelH)) { closeForm(); return true; }
            return true;
        }

        if (left && inside(mx, my, proxyX, proxyY, proxyW, proxyH)) { openProxy(); return true; }
        if (left && inside(mx, my, addX, addY, addW, addH)) { openForm(-1); return true; }
        if (left && inside(mx, my, refreshX, refreshY, refreshW, refreshH)) { refreshList(); return true; }
        if (left && inside(mx, my, backX, backY, backW, backH)) { beginClose(); return true; }

        if (inside(mx, my, listX, listY, listW, listH)) {
            float sOff = scroll.getScroll();
            float delS = 45;
            float delX = cardX + cardW - delS - 13;
            for (int i = 0; i < entries.size(); i++) {
                Entry e = entries.get(i);
                if (e.removing) continue;
                float eY = e.displayY + sOff;
                float delY = eY + (CARD_H - delS) / 2f;
                if (mx >= cardX && mx <= cardX + cardW && my >= eY && my <= eY + CARD_H) {

                    if (right) { openForm(i); return true; }
                    if (inside(mx, my, delX, delY, delS, delS)) { removeEntry(i); return true; }
                    connect(e);
                    return true;
                }
            }
            return true;
        }
        return super.mouseClicked(click, bl);
    }

    @Override
    public boolean mouseReleased(net.minecraft.client.gui.Click click) {
        mouseDown = false;
        return super.mouseReleased(click);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double h, double v) {
        if (!modalOpen()) scroll.handleScroll(v * 2.5);
        return true;
    }

    @Override
    public boolean charTyped(CharInput input) {
        if (proxyOpen && proxyFocusedField != 0) {
            StringBuilder buffer = proxyBuffer();
            int cp = input.codepoint();
            if (cp >= 32 && cp < 127) {
                if (selectAll) { buffer.setLength(0); selectAll = false; }
                if (buffer.length() < 255) { buffer.append((char) cp); cursorStart = System.currentTimeMillis(); clearProxyStatus(); }
                return true;
            }
        }
        if (formOpen && focusedField != 0) {
            StringBuilder buf = focusedField == 1 ? nameInput : addrInput;
            int cp = input.codepoint();
            if (cp >= 32 && cp < 127) {
                if (selectAll) { buf.setLength(0); selectAll = false; }
                if (buf.length() < 64) { buf.append((char) cp); cursorStart = System.currentTimeMillis(); }
                return true;
            }
        }
        return super.charTyped(input);
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        int key = input.key();
        if (key == GLFW.GLFW_KEY_ESCAPE) {
            if (proxyOpen) { closeProxy(); return true; }
            if (formOpen) { closeForm(); return true; }
            beginClose();
            return true;
        }
        if (proxyOpen && proxyFocusedField != 0) {
            StringBuilder buffer = proxyBuffer();
            boolean ctrl = ClipboardUtil.isCtrl(input.modifiers());
            if (ctrl && key == GLFW.GLFW_KEY_A) { selectAll = buffer.length() > 0; return true; }
            if (ctrl && key == GLFW.GLFW_KEY_C) { if (buffer.length() > 0) ClipboardUtil.set(buffer.toString()); return true; }
            if (ctrl && key == GLFW.GLFW_KEY_X) {
                if (buffer.length() > 0) { ClipboardUtil.set(buffer.toString()); buffer.setLength(0); clearProxyStatus(); }
                selectAll = false; return true;
            }
            if (ctrl && key == GLFW.GLFW_KEY_V) {
                String value = ClipboardUtil.appendFiltered(selectAll ? "" : buffer.toString(), ClipboardUtil.get(), 255, ClipboardUtil.MODE_ASCII);
                buffer.setLength(0); buffer.append(value); selectAll = false; cursorStart = System.currentTimeMillis(); clearProxyStatus(); return true;
            }
            if (key == GLFW.GLFW_KEY_BACKSPACE) {
                if (selectAll) { buffer.setLength(0); selectAll = false; }
                else if (buffer.length() > 0) { if (ctrl) buffer.setLength(0); else buffer.deleteCharAt(buffer.length() - 1); }
                cursorStart = System.currentTimeMillis(); clearProxyStatus(); return true;
            }
            if (key == GLFW.GLFW_KEY_TAB) { proxyFocusedField = proxyFocusedField == 3 ? 1 : proxyFocusedField + 1; selectAll = false; cursorStart = System.currentTimeMillis(); return true; }
            if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) { saveProxy(); return true; }
        }
        if (formOpen && focusedField != 0) {
            StringBuilder buf = focusedField == 1 ? nameInput : addrInput;
            boolean ctrl = ClipboardUtil.isCtrl(input.modifiers());
            if (ctrl && key == GLFW.GLFW_KEY_A) {
                selectAll = buf.length() > 0;
                return true;
            }
            if (ctrl && key == GLFW.GLFW_KEY_C) {
                if (buf.length() > 0) ClipboardUtil.set(buf.toString());
                return true;
            }
            if (ctrl && key == GLFW.GLFW_KEY_X) {
                if (buf.length() > 0) { ClipboardUtil.set(buf.toString()); buf.setLength(0); cursorStart = System.currentTimeMillis(); }
                selectAll = false;
                return true;
            }
            if (ctrl && key == GLFW.GLFW_KEY_V) {
                String base = selectAll ? "" : buf.toString();
                String res = ClipboardUtil.appendFiltered(base, ClipboardUtil.get(), 64, ClipboardUtil.MODE_ASCII);
                buf.setLength(0); buf.append(res);
                selectAll = false; cursorStart = System.currentTimeMillis();
                return true;
            }
            if (key == GLFW.GLFW_KEY_BACKSPACE) {
                if (selectAll) { buf.setLength(0); selectAll = false; cursorStart = System.currentTimeMillis(); }
                else if (buf.length() > 0) {
                    if (ctrl) buf.setLength(0); else buf.deleteCharAt(buf.length() - 1);
                    cursorStart = System.currentTimeMillis();
                }
                return true;
            }
            if (key == GLFW.GLFW_KEY_TAB) { selectAll = false; focusedField = focusedField == 1 ? 2 : 1; cursorStart = System.currentTimeMillis(); return true; }
            if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) { selectAll = false; saveForm(); return true; }
        }
        return super.keyPressed(input);
    }

    @Override
    public boolean shouldCloseOnEsc() { return false; }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float deltaTicks) {
    }

    private static boolean inside(float px, float py, float x, float y, float w, float h) {
        return px >= x && px <= x + w && py >= y && py <= y + h;
    }

    private void openForm(int index) {
        formOpen = true;
        editIndex = index;
        focusedField = 1;
        selectAll = false;
        cursorStart = System.currentTimeMillis();
        nameInput.setLength(0);
        addrInput.setLength(0);
        if (index >= 0 && index < entries.size()) {
            ServerInfo info = entries.get(index).info;
            if (info.name != null) nameInput.append(info.name);
            if (info.address != null) addrInput.append(info.address);
        }
    }

    private void closeForm() {
        formOpen = false;
        focusedField = 0;
        selectAll = false;
    }

    private void openProxy() {
        ProxyProfile profile = ProxyConfig.currentProfile();
        proxyOpen = true;
        proxyTesting = false;
        proxyTestGeneration++;
        proxyEnabled = ProxyConfig.isEnabled();
        proxyType = profile.type == null ? ProxyProfile.Type.SOCKS5 : profile.type;
        proxyEndpoint.setLength(0); proxyEndpoint.append(profile.endpoint == null ? "" : profile.endpoint);
        proxyUsername.setLength(0); proxyUsername.append(profile.username == null ? "" : profile.username);
        proxyPassword.setLength(0); proxyPassword.append(profile.password == null ? "" : profile.password);
        proxyFocusedField = 1;
        selectAll = false;
        String lastFailure = ProxyConfig.lastFailure();
        proxyStatus = proxyEnabled && lastFailure != null
                ? t("Last proxy error: ", "Last proxy error: ") + lastFailure
                : "";
        proxyStatusGood = false;
        cursorStart = System.currentTimeMillis();
    }

    private void closeProxy() {
        proxyOpen = false;
        proxyTesting = false;
        proxyTestGeneration++;
        proxyFocusedField = 0;
        selectAll = false;
    }

    private ProxyProfile proxyProfile() {
        return new ProxyProfile(proxyEndpoint.toString(), proxyType, proxyUsername.toString(), proxyPassword.toString());
    }

    private void focusProxy(int field) {
        proxyFocusedField = field;
        selectAll = false;
        cursorStart = System.currentTimeMillis();
    }

    private StringBuilder proxyBuffer() {
        return switch (proxyFocusedField) {
            case 2 -> proxyUsername;
            case 3 -> proxyPassword;
            default -> proxyEndpoint;
        };
    }

    private void clearProxyStatus() {
        proxyStatus = "";
        proxyStatusGood = false;
    }

    private void testProxy() {
        if (proxyTesting) return;
        ProxyProfile profile = proxyProfile();
        if (!profile.isValid()) {
            proxyStatus = t("Invalid proxy data", "Invalid proxy settings");
            proxyStatusGood = false;
            return;
        }
        proxyTesting = true;
        proxyStatus = "";
        int generation = ++proxyTestGeneration;
        ProxyTester.test(profile).thenAccept(result -> {
            MinecraftClient client = MinecraftClient.getInstance();
            if (client != null) client.execute(() -> {
                if (!proxyOpen || generation != proxyTestGeneration) return;
                proxyTesting = false;
                proxyStatusGood = ProxyTester.isSuccess(result);
                proxyStatus = proxyStatusGood
                        ? t("Proxy works", "Proxy works")
                            + result.substring(ProxyTester.SUCCESS_PREFIX.length())
                        : (russian ? result.replace("Connection failed", "Connection error") : result);
            });
        });
    }

    private void saveProxy() {
        ProxyProfile profile = proxyProfile();
        if (proxyEnabled && !profile.isValid()) {
            proxyStatus = t("Invalid proxy data", "Invalid proxy settings");
            proxyStatusGood = false;
            return;
        }
        ProxyConfig.saveForCurrentAccount(proxyEnabled, profile);
        closeProxy();
    }

    private void saveForm() {
        String name = nameInput.toString().trim();
        String addr = addrInput.toString().trim();
        if (name.isEmpty()) name = addr;
        if (addr.isEmpty()) { closeForm(); return; }

        if (editIndex >= 0 && editIndex < serverList.size()) {
            ServerInfo info = serverList.get(editIndex);
            info.name = name;
            info.address = addr;
        } else {
            ServerInfo info = new ServerInfo(name, addr, ServerInfo.ServerType.OTHER);
            serverList.add(info, false);
        }
        serverList.saveFile();
        rebuildEntries();
        closeForm();
        pingAll();
    }

    private void refreshList() {
        stopPinging();
        serverList.loadFile();
        rebuildEntries();
        pingAll();

        introStartMillis = System.currentTimeMillis();
    }

    private void beginClose() {
        if (closing) return;
        closing = true;
        closeVignetteFrameRendered = false;
        closeStartMillis = System.currentTimeMillis();
    }

    private void removeEntry(int index) {
        if (index < 0 || index >= entries.size()) return;
        Entry e = entries.get(index);
        e.removing = true;
        e.alpha.run(0.0, 0.25, Easings.CUBIC_OUT);
        e.xAnim.run(60.0, 0.25, Easings.CUBIC_OUT);
        if (e.icon != null) { try { e.icon.destroy(); } catch (Throwable ignored) {} e.icon = null; e.faviconLoaded = false; }
        try {
            serverList.remove(e.info);
            serverList.saveFile();
        } catch (Throwable ignored) {}
    }

    @Override
    public void removed() {
        stopPinging();
        pingPool.shutdownNow();
        for (Entry e : entries) {
            if (e.icon != null) { try { e.icon.destroy(); } catch (Throwable ignored) {} e.icon = null; }
        }
        super.removed();
    }

    private void cancelPingTasks() {
        for (java.util.concurrent.Future<?> task : pingTasks) {
            if (task != null) task.cancel(true);
        }
        pingTasks.clear();
    }

    private void connect(Entry e) {
        if (connecting) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || e == null || e.info == null
                || e.info.address == null || e.info.address.isBlank()) {
            if (mc != null) {
                mc.setScreen(new net.minecraft.client.gui.screen.DisconnectedScreen(
                        this, Text.translatable("connect.failed"),
                        Text.literal(t("Server address is not set", "Server address is empty"))));
            }
            return;
        }

        connecting = true;
        stopPinging();
        try {
            ServerAddress addr = ServerAddress.parse(e.info.address);
            ConnectScreen.connect(this, mc, addr, e.info, false, null);
        } catch (Throwable t) {
            connecting = false;
            String detail = t.getMessage() == null || t.getMessage().isBlank()
                    ? t.getClass().getSimpleName() : t.getMessage();
            System.err.println("[RealClient] connect failed: " + detail);
            mc.setScreen(new net.minecraft.client.gui.screen.DisconnectedScreen(
                    this, Text.translatable("connect.failed"), Text.literal(detail)));
        }
    }
}
