package vesence.ui;

import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.input.CharInput;
import net.minecraft.client.gui.screen.option.OptionsScreen;
import net.minecraft.client.texture.AbstractTexture;
import net.minecraft.client.texture.GlTexture;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.Util;
import org.lwjgl.glfw.GLFW;

import vesence.Vesence;
import vesence.hmi.script_wrappers.C;
import vesence.renderengine.MainFramebufferBridge;
import vesence.renderengine.providers.GlState;
import vesence.renderengine.render.BlendMode;
import vesence.renderengine.render.Renderer2D;
import vesence.renderengine.render.pipeline.FrameBlurCache;
import vesence.utils.render.BorderRadius;
import vesence.utils.render.ColorUtil;
import vesence.utils.render.MonoColor;
import vesence.utils.render.math.animation.anim.util.Animation2;
import vesence.utils.render.math.animation.anim.util.Easings;
import vesence.utils.render.text.ColorFormat;
import vesence.utils.render.text.FontObject;
import vesence.utils.render.text.FontRegistry;
import vesence.utils.render.ttf.TtfFonts;
import vesence.utils.render.utils.SoundUtil;

import java.awt.*;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

@Environment(EnvType.CLIENT)
public class MainScreen extends Screen {

    private static final float BTN_W       = 155;
    private static final float BOTTOM_BTN_W = 125;
    private static final float BTN_H       = 75;
    private static final float COMPACT_H   = 42;
    private static final float TOP_ROW_H   = 34;
    private static final float BOT_ROW_H   = 34;
    private static final float ICON_SIZE   = 22;
    private static final float BTN_RADIUS  = 5;
    private static final float BTN_BLUR_A  = 0.55f;

    private static final float GRID_COLS = 2;
    private static final float COL_GAP = 10;
    private static final float ROW_GAP = 7;
    private static final float DESC_SIZE = 13;
    private static final float DESC_LINE_GAP = -2;

    private static final float TITLE_SIZE = 55;
    private static final float TITLE_GAP  = 32f;

    private static final Identifier BG_TEXTURE = Identifier.of("vesence", "images/mac/figma.png");
    private static final Identifier MENU_BACKGROUND_TEXTURE = Identifier.of("vesence", "images/main_menu/background.png");
    private static final Identifier SINGLE_PLAYER_TEXTURE = Identifier.of("vesence", "images/main_menu/single_player.png");
    private static final Identifier MULTI_PLAYER_TEXTURE = Identifier.of("vesence", "images/main_menu/multi_player.png");
    private static final Identifier RU_FLAG_TEXTURE = Identifier.of("vesence", "images/main_menu/ru.png");
    private static final Identifier UK_FLAG_TEXTURE = Identifier.of("vesence", "images/main_menu/uk.png");

    private static final String BG_VIDEO_RESOURCE = "assets/vesence/videos/menu";
    private VideoBackground videoBg;

    private boolean revealFromServerMenu;
    private long vignetteRevealStartMillis;

    private static final float VIGNETTE_REVEAL_DURATION = 0.52f;
    private static final float SERVER_MENU_TRANSITION_DURATION = 0.52f;
    private boolean openingServerMenu;
    private boolean serverMenuTransitionQueued;
    private boolean serverMenuVignetteFrameRendered;
    private long serverMenuTransitionStartMillis;

    private static final float BG_ZOOM_INITIAL = 1.08f;
    private static final float BG_ZOOM_NORMAL = 1.0f;
    private static final float BG_ZOOM_SPEED = 3f;

    private static final float CHAR_DROP_HEIGHT = 30f;
    private static final float CHAR_ANIM_DURATION = 0.5f;
    private static final float CHAR_DELAY = 0.06f;
    private static final float BTN_ANIM_DURATION = 0.6f;
    private static final float BTN_DELAY = 0.1f;
    private static final float BTN_START_DELAY = 0.3f;

    private static final float INTRO_DURATION   = 0.52f;
    private static final float INTRO_STAGGER     = 0.045f;
    private static final float INTRO_Y_SLIDE     = 34f;
    private static final float INTRO_TITLE_DROP  = 60f;
    private static final float TEXT_BLUR_STRENGTH = 10f;
    private static final float LOGO_GLOW_PADDING = 28f;
    private static final float LOGO_GLOW_BLUR = 45;
    private static final float MENU_LOGO_SIZE = 80;
    // Kept for compatibility with the legacy renderer below; the DevBlogs
    // panel is no longer invoked from the main menu.
    private static final float DEV_BLOGS_PANEL_W = 410f;
    private static final float DEV_BLOGS_PANEL_H = 385f;
    private static final float DEV_BLOGS_PANEL_RADIUS = 12f;
    // Refreshed every frame in renderVesence so the menu follows the GUI theme live.
    private static int MENU_TEXT_GRAY = MonoColor.getColor(190, 193, 200, 225);
    private static int MENU_TEXT_WHITE = MonoColor.getColor(255, 255, 255, 255);
    private static final int MENU_SHADOW = MonoColor.getColor(0, 0, 0, 48);
    private static final float BUTTON_RIPPLE_DURATION = 0.58f;
    private long introStartMillis = 0L;
    private long initMillis = 0L;

    private float currentBgZoom = BG_ZOOM_INITIAL;
    private float targetBgZoom = BG_ZOOM_INITIAL;

    private static volatile boolean handlerRegistered = false;
    private static boolean greetingSoundPlayed = false;
    Renderer2D renderer2D;
    private final SettingsWindow settingsWindow = new SettingsWindow();
    private final AccountSwitcherWindow accountSwitcher = new AccountSwitcherWindow();
    private final MenuParticles menuParticles = new MenuParticles();
    private final DiscordAvatar discordAvatar = new DiscordAvatar();

    private static final float ICON_BTN_SIZE = 16;
    private static final float VANILLA_BTN_W = BOTTOM_BTN_W;
    private static final float VANILLA_BTN_H = BOT_ROW_H;
    private static final float VANILLA_BTN_PAD = 14f;

    private final Animation2 langHoverAnim = new Animation2();
    private final Animation2 langPressAnim = new Animation2();
    private final Animation2 profileHoverAnim = new Animation2();
    private final Animation2 profilePressAnim = new Animation2();
    private float profileFBX, profileFBY, profileFBW, profileFBH;

    public static void registerEventHandler() {
        handlerRegistered = true;
    }

    private static class Button {
        String name;
        final String icon;
        String description;
        final Runnable action;
        final Animation2 hoverAnim = new Animation2();
        final Animation2 pressAnim = new Animation2();
        final Animation2 expandAnim = new Animation2();
        long rippleStartMillis;
        float rippleOriginX;
        float rippleOriginY;
        float x, y, w;

        Button(String name, String icon, String description, Runnable action) {
            this.name = name;
            this.icon = icon;
            this.description = description;
            this.action = action;
            hoverAnim.set(0.0);
            pressAnim.set(0.0);
            expandAnim.set(0.0);
        }
    }

    private final List<Button> buttons = new ArrayList<>();
    private final Animation2 openAnim = new Animation2();
    private float devBlogsScroll;
    private boolean mouseDown = false;
    private int pressedIndex = -1;
    private float smoothedMouseX = Float.NaN;
    private float smoothedMouseY = Float.NaN;
    private float titleParallaxX;
    private float titleParallaxY;
    private long rainStartMillis;
    private float currentMenuScale = 1.25f;
    private float currentOffsetY = 0f;
    private float uniformExpandedH = COMPACT_H;
    private float langBtnFBX, langBtnFBY, langBtnFBW, langBtnFBH;

    private float langFlagX, langFlagY, langFlagW, langFlagH, langFlagGap;
    private float telegramX, telegramW, siteX, siteW, devBlogsX, devBlogsW, socialLinksY, socialLinksH;
    private final Animation2 telegramHover = new Animation2();
    private final Animation2 siteHover = new Animation2();
    private final Animation2 devBlogsHover = new Animation2();
    private float vanillaBtnX, vanillaBtnY, vanillaBtnW, vanillaBtnH;
    private boolean vanillaBtnPressed = false;
    private final Animation2 vanillaHoverAnim = new Animation2();
    private final Animation2 vanillaPressAnim = new Animation2();
    private long vanillaRippleStartMillis;
    private float vanillaRippleOriginX;
    private float vanillaRippleOriginY;

    private String t(String ru, String eng) {
        return settingsWindow.t(ru, eng);
    }

    private float buttonHeight(int index) {
        return index <= 2 ? TOP_ROW_H : BOT_ROW_H;
    }

    private float buttonWidth(int index) {
        if (index <= 2) return GRID_COLS * BTN_W + (GRID_COLS - 1) * COL_GAP;
        return BOTTOM_BTN_W;
    }

    private boolean splashFadeStarted(MinecraftClient mc) {
        net.minecraft.client.gui.screen.Overlay overlay = mc.getOverlay();
        if (overlay == null) return true;
        if (overlay instanceof net.minecraft.client.gui.screen.SplashOverlay) {
            try {
                long t = ((vesence.mixin.SplashOverlayAccessor) overlay).getReloadCompleteTime();
                return t > -1L;
            } catch (Throwable ignored) {}
        }
        return false;
    }

    private float introProgress(int order) {
        if (introStartMillis == 0L) return 0f;
        float elapsed = (System.currentTimeMillis() - introStartMillis) / 1000f;
        float local = (elapsed - order * INTRO_STAGGER) / INTRO_DURATION;
        if (local <= 0f) return 0f;
        if (local >= 1f) return 1f;
        return (float) Easings.SINE_BOTH.ease(local);
    }

    private void introText(Renderer2D r, FontObject fo, float x, float y, float size, String s,
                           int color, float letterSpacing, int order, boolean blur) {
        float p = introProgress(order);
        float yOff = (1f - p) * INTRO_Y_SLIDE;
        int baseA = (color >>> 24) & 0xFF;
        int a = Math.round(baseA * p);
        if (a <= 1) return;
        int col = ColorUtil.replAlpha(color, a);
        r.text(fo, x, y + yOff, size, s, col, letterSpacing);
        if (blur) {
            r.textBlur(fo, x, y + yOff, size, s, col, letterSpacing, TEXT_BLUR_STRENGTH);
        }
    }

    private void introText(Renderer2D r, FontObject fo, float x, float y, float size, String s,
                           int color, float letterSpacing, int order) {
        introText(r, fo, x, y, size, s, color, letterSpacing, order, false);
    }

    private static final class MenuParticles {
        private static final Identifier BLOOM_TEXTURE = Identifier.of("vesence", "textures/particle/bloom.png");
        private static final int DUST_COUNT = 150;
        private static final int LARGE_COUNT = 7;
        private final java.util.Random random = new java.util.Random(0x735EACE);
        private final List<Particle> particles = new ArrayList<>();
        private int width, height;
        private long lastNanos;
        private float lastMouseX = Float.NaN, lastMouseY = Float.NaN;

        private static final class Particle {
            float x, y, vx, vy, size, life, maxLife, phase;
            boolean large, burst;
        }

        private void reset(int sw, int sh) {
            width = sw; height = sh;
            particles.clear();

            lastNanos = System.nanoTime();
        }

        private void respawn(Particle p, boolean anywhere) {
            p.x = random.nextFloat() * Math.max(1, width);
            p.y = anywhere ? random.nextFloat() * Math.max(1, height) : -8f;
            p.vx = p.large ? (random.nextFloat() - 0.5f) * 10f : (random.nextFloat() - 0.5f) * 3.5f;
            p.vy = p.large ? 4f + random.nextFloat() * 8f : 5f + random.nextFloat() * 12f;
            p.size = p.large ? 2.2f + random.nextFloat() * 2.8f : 0.65f + random.nextFloat() * 1.35f;
            p.maxLife = p.large ? 8f + random.nextFloat() * 8f : 7f + random.nextFloat() * 8f;
            p.life = anywhere ? random.nextFloat() * p.maxLife : 0f;
            p.phase = random.nextFloat() * 6.28318f;
        }

        private void render(Renderer2D r, int sw, int sh, float mouseX, float mouseY) {
            if (sw != width || sh != height || particles.isEmpty()) reset(sw, sh);
            long now = System.nanoTime();
            float dt = Math.min(0.05f, Math.max(0.001f, (now - lastNanos) / 1_000_000_000f));
            lastNanos = now;
            if (Float.isFinite(mouseX) && Float.isFinite(mouseY)) {
                if (Float.isFinite(lastMouseX)) {
                    float dx = mouseX - lastMouseX, dy = mouseY - lastMouseY;
                    float distance = (float) Math.sqrt(dx * dx + dy * dy);
                    if (distance > 2.5f) {
                        int count = Math.min(4, 1 + (int) (distance / 18f));
                        for (int i = 0; i < count; i++) spawnTrail(mouseX, mouseY, dx, dy);
                    }
                }
                lastMouseX = mouseX; lastMouseY = mouseY;
            }
            for (Particle p : particles) {
                p.life += dt;
                float wind = (float) Math.sin(p.life * 0.65f + p.phase) * (p.large ? 4f : 1.8f);
                p.vx += (wind - p.vx) * dt * 0.22f;
                p.x += p.vx * dt;
                p.y += p.vy * dt;
                if (p.life > p.maxLife || p.y > sh + 10 || p.x < -15 || p.x > sw + 15) {
                    p.life = p.maxLife;
                    continue;
                }
                float fadeIn = Math.min(1f, p.life * 1.8f);
                float fadeOut = Math.min(1f, Math.max(0f, (p.maxLife - p.life) * 0.55f));
                float alpha = fadeIn * fadeOut * (p.burst
                        ? (p.large ? 0.62f : 0.40f)
                        : (p.large ? 0.34f : 0.19f));
                if (alpha <= 0.002f) continue;
                int color = MonoColor.getColor(255, 255, 255, Math.round(alpha * 255f));
                if (p.large) {
                    float glowSize = p.size * 5.0f;
                    r.drawImage(BLOOM_TEXTURE, p.x - glowSize * 0.5f, p.y - glowSize * 0.5f,
                            glowSize, glowSize, MonoColor.getColor(255, 255, 255, Math.round(alpha * 75f)), false, 0f);
                }
                float spriteSize = p.large ? p.size * 2.5f : p.size * 2.2f;
                r.drawImage(BLOOM_TEXTURE, p.x - spriteSize * 0.5f, p.y - spriteSize * 0.5f,
                        spriteSize, spriteSize, color, false, 0f);
            }
            particles.removeIf(p -> p.life >= p.maxLife);
        }

        private void spawnTrail(float x, float y, float dx, float dy) {
            Particle p = new Particle();
                p.large = random.nextFloat() < 0.035f;
            p.burst = false;
            p.x = x + (random.nextFloat() - 0.5f) * 7f;
            p.y = y + (random.nextFloat() - 0.5f) * 7f;
            p.size = p.large ? 2.0f + random.nextFloat() * 2.2f : 0.7f + random.nextFloat() * 1.2f;
            p.vx = -dx * 0.12f + (random.nextFloat() - 0.5f) * 10f;
            p.vy = -dy * 0.12f + (random.nextFloat() - 0.5f) * 10f;
            p.maxLife = p.large ? 1.8f + random.nextFloat() * 1.2f : 0.8f + random.nextFloat() * 0.8f;
            p.life = 0f; p.phase = random.nextFloat() * 6.28318f;
            if (particles.size() > DUST_COUNT + LARGE_COUNT + 45) particles.remove(0);
            particles.add(p);
        }

        private void burst(float x, float y) {
            for (Particle p : particles) {
                float dx = p.x - x, dy = p.y - y;
                float dist2 = dx * dx + dy * dy;
                if (dist2 > 230f * 230f) continue;
                float dist = (float) Math.sqrt(Math.max(1f, dist2));
                float impulse = 110f / (dist + 24f);
                p.vx += dx / dist * impulse;
                p.vy += dy / dist * impulse;
                p.life = Math.min(p.maxLife - 0.05f, p.life + 0.35f);
            }
            for (int i = 0; i < 34; i++) {
                Particle p = new Particle(); p.large = i < 3;
                p.burst = true;
                p.x = x; p.y = y; p.size = p.large ? 2.5f : 1f + random.nextFloat();
                float a = random.nextFloat() * 6.28318f;
                float speed = p.large ? 55f + random.nextFloat() * 45f : 25f + random.nextFloat() * 55f;
                p.vx = (float) Math.cos(a) * speed; p.vy = (float) Math.sin(a) * speed;
                p.maxLife = p.large ? 1.15f : 0.65f + random.nextFloat() * 0.45f; p.life = 0f;
                p.phase = random.nextFloat() * 6.28318f;
                if (particles.size() > DUST_COUNT + LARGE_COUNT + 24) particles.remove(0);
                particles.add(p);
            }
        }

        private void renderBurstOverlay(Renderer2D r) {
            for (Particle p : particles) {
                if (!p.burst || p.life >= p.maxLife) continue;
                float fadeIn = Math.min(1f, p.life * 7f);
                float fadeOut = Math.min(1f, Math.max(0f, (p.maxLife - p.life) * 2.4f));
                float alpha = fadeIn * fadeOut * (p.large ? 0.62f : 0.40f);
                if (alpha <= 0.01f) continue;
                float size = p.large ? p.size * 4.8f : p.size * 2.8f;
                r.drawImage(BLOOM_TEXTURE, p.x - size * 0.5f, p.y - size * 0.5f, size, size,
                        MonoColor.getColor(255, 255, 255, Math.round(alpha * 255f)), false, 0f);
            }
        }
    }

    private static final class DiscordAvatar {
        private static final Identifier TEXTURE = Identifier.of("vesence", "menu/discord_avatar.png");
        private String requestedKey = "";
        private volatile boolean loading;
        private volatile boolean ready;

        private void update() {
            // Keep the title screen self-contained; do not fetch a remote Discord avatar.
        }

        private void render(Renderer2D r, float centerX, float y, float size, float alpha) {
            update();
            float x = centerX - size * 0.5f;
            if (ready) {
                r.drawImage(TEXTURE, x, y, size, size,
                        MonoColor.getColor(255, 255, 255, Math.round(255f * alpha)), false, size * 0.5f);
                r.rectOutline(x, y, size, size, size * 0.5f,
                        MonoColor.getColor(255, 255, 255, Math.round(34f * alpha)), 1f);
                return;
            }
            int themeRgb = vesence.renderengine.render.Renderer2D.ColorUtil.getClientColor();
            r.rect(x, y, size, size, size * 0.5f, ColorUtil.getColor(themeRgb >> 16 & 0xFF, themeRgb >> 8 & 0xFF, themeRgb & 0xFF, Math.round(90f * alpha)));
            String username = MinecraftClient.getInstance().getSession().getUsername();
            String letter = username == null || username.isBlank() ? "V" : username.substring(0, 1).toUpperCase();
            r.textCenter(FontRegistry.OUT_MED, centerX, y + size * 0.5f + 11f, 34f, letter,
                    MonoColor.getColor(255, 255, 255, Math.round(230f * alpha)));
        }
    }

    private void drawMenuShadow(Renderer2D renderer, float x, float y, float w, float h, float radius) {
        renderer.shadow(x, y, w, h, radius, 7f, 0.5f, MENU_SHADOW);
    }

    private void introText(Renderer2D r, FontObject fo, float x, float y, float size, String s,
                           int[] colors, float letterSpacing, int order, boolean blur) {
        float p = introProgress(order);
        float yOff = (1f - p) * INTRO_Y_SLIDE;
        if (p <= 0.01f) return;
        r.pushAlpha(p);
        try {
            r.text(fo, x, y + yOff, size, s, colors, 0, letterSpacing);
            if (blur) {
                r.textBlur(fo, x, y + yOff, size, s, colors, letterSpacing, TEXT_BLUR_STRENGTH);
            }
        } finally {
            r.popAlpha();
        }
    }

    private void introText(Renderer2D r, FontObject fo, float x, float y, float size, String s,
                           int[] colors, float letterSpacing, int order) {
        introText(r, fo, x, y, size, s, colors, letterSpacing, order, false);
    }

    private float toLogicalX(float fbX, float sw) {
        float cx = sw / 2f;
        return (fbX - cx) / currentMenuScale + cx;
    }

    private float toLogicalY(float fbY, float sh) {
        float cy = sh / 2f;
        return (fbY - cy - currentOffsetY) / currentMenuScale + cy;
    }

    public MainScreen() {
        super(Text.literal("RealClient Menu"));
    }

    public void revealBackgroundFromVignette() {
        revealFromServerMenu = true;
    }

    @Override
    public void init() {
        super.init();
        buttons.clear();
        vanillaHoverAnim.set(0.0);
        vanillaPressAnim.set(0.0);
        vanillaBtnPressed = false;
        vanillaRippleStartMillis = 0L;
        MainScreenHelper.clearVanillaBypass();

        MinecraftClient mc = MinecraftClient.getInstance();

        buttons.add(new Button("Single Player", "e",
                "Here you can visually inspect and\nexperience functions without\nany restrictions with anti cheat", () ->
                mc.setScreen(new net.minecraft.client.gui.screen.world.SelectWorldScreen(this))));
        buttons.add(new Button("Multi Player", "x",
                "Here you can experience all the\nfunctionality of the client on\ndifferent servers", () ->
                beginServerMenuTransition()));
        buttons.add(new Button("Account Swap", "y",
                "Manage your accounts", () ->
                accountSwitcher.open()));
        buttons.add(new Button("Settings", "h",
                "Here you can customize the game\nalong and across, removing\nunnecessary elementals.", () ->
                mc.setScreen(new OptionsScreen(this, mc.options))));
        buttons.add(new Button("Quit", "A",
                "Meet me after a while again :)", () ->
                mc.scheduleStop()));

        openAnim.set(1.0);
        introStartMillis = 0L;
        initMillis = System.currentTimeMillis();
        openingServerMenu = false;
        serverMenuTransitionQueued = false;
        serverMenuVignetteFrameRendered = false;
        if (revealFromServerMenu) {
            vignetteRevealStartMillis = System.currentTimeMillis();
            revealFromServerMenu = false;
        } else {
            vignetteRevealStartMillis = 0L;
        }
        settingsWindow.reset();
        smoothedMouseX = Float.NaN;
        smoothedMouseY = Float.NaN;
        titleParallaxX = 0f;
        titleParallaxY = 0f;
        rainStartMillis = System.currentTimeMillis();
        currentBgZoom = BG_ZOOM_NORMAL;
        targetBgZoom = BG_ZOOM_NORMAL;

        videoBg = VideoBackground.of(BG_VIDEO_RESOURCE);

        ensureMenuMusic();
        playGreetingSound();
    }

    private static synchronized void playGreetingSound() {
        if (greetingSoundPlayed) return;
        greetingSoundPlayed = true;
        SoundUtil.playUi("menu_greeting", 0.8F, 500L);
    }

    public static synchronized void ensureMenuMusic() {
    }

    public static synchronized void stopMenuMusic() {
    }

    public static boolean isMenuMusicActive() {
        return false;
    }

    public static boolean shouldMuteVanillaMenuMusic() {
        return false;
    }

    public static boolean isMenuMusicSound(net.minecraft.client.sound.SoundInstance sound) {
        return false;
    }

    public static void setMenuMusicVolume(float volume) {
    }

    private void beginServerMenuTransition() {
        if (openingServerMenu) return;
        openingServerMenu = true;
        serverMenuTransitionQueued = false;
        serverMenuVignetteFrameRendered = false;
        serverMenuTransitionStartMillis = System.currentTimeMillis();
    }

    private void drawBackground(Renderer2D renderer, int sw, int sh, float zoom, float mouseX, float mouseY) {

        Identifier vid = null;
        if (videoBg != null) {
            try {
                vid = videoBg.currentFrameId();
            } catch (Throwable t) {
                vid = null;
            }
        }

        if (vid != null && videoBg.getWidth() > 0 && videoBg.getHeight() > 0) {

            drawMenuBackgroundTexture(renderer, vid, 0, 0, sw, sh, mouseX, mouseY, true);
        } else {

            float zoomedWidth = sw * zoom;
            float zoomedHeight = sh * zoom;
            float offsetX = (sw - zoomedWidth) / 2f;
            float offsetY = (sh - zoomedHeight) / 2f;
            drawMenuBackgroundTexture(renderer, MENU_BACKGROUND_TEXTURE,
                    offsetX, offsetY, zoomedWidth, zoomedHeight, mouseX, mouseY, false);
        }
        renderer.gradient(0, 0, sw, sh, 0, MonoColor.getColor(0,0,0, 0),
                MonoColor.getColor(0,0,0, 0),MonoColor.getColor(0,0,0, 125),
                MonoColor.getColor(0,0,0, 125));

    }

    private void drawMenuBackgroundTexture(Renderer2D renderer, Identifier textureId,
                                           float x, float y, float width, float height,
                                           float mouseX, float mouseY, boolean videoFrame) {

        int texture = getGlId(textureId);

        if (videoFrame) renderer.drawImage(textureId, x, y, width, height, -1, false, 0f);
        else renderer.drawImage(textureId, x, y, width, height);
    }

    private void updateButtonTranslations() {
        if (buttons.size() < 5) return;
        // Client UI is always English (this does not affect the game's own language).
        buttons.get(0).name = "Single Player";
        buttons.get(1).name = "Multi Player";
        buttons.get(2).name = "Account Swap";
        buttons.get(3).name = "Settings";
        buttons.get(4).name = "Quit";
    }

    public static int getGlId(Identifier id) {
        try {
            MinecraftClient mc = MinecraftClient.getInstance();
            if (mc == null) return 0;
            AbstractTexture tex = mc.getTextureManager().getTexture(id);
            if (tex == null) return 0;
            GpuTextureView view = tex.getGlTextureView();
            if (view == null) return 0;
            GpuTexture gpuTex = view.texture();
            if (gpuTex instanceof GlTexture glTex) return glTex.getGlId();
        } catch (Exception ignored) {}
        return 0;
    }

    private void renderVesence(Renderer2D renderer, int sw, int sh, MinecraftClient mc) {
        if (renderer == null || mc.getWindow() == null) return;
        ensureMenuMusic();
        this.renderer2D = renderer;
        MENU_TEXT_GRAY = MonoColor.getColor(190, 193, 200, 225);
        MENU_TEXT_WHITE = MonoColor.getColor(255, 255, 255, 255);
        // Start the entrance once the splash faded - but never stay invisible: if the
        // splash overlay is stuck (e.g. after returning from a world), time out after 3s.
        if (introStartMillis == 0L && (splashFadeStarted(mc)
                || (initMillis != 0L && System.currentTimeMillis() - initMillis > 3000L))) {
            introStartMillis = System.currentTimeMillis();
        }
        double[] glfwX = new double[1], glfwY = new double[1];
        GLFW.glfwGetCursorPos(mc.getWindow().getHandle(), glfwX, glfwY);
        double fbRatioX = (double) sw / mc.getWindow().getWidth();
        double fbRatioY = (double) sh / mc.getWindow().getHeight();
        float fbMX = (float)(glfwX[0] * fbRatioX);
        float fbMY = (float)(glfwY[0] * fbRatioY);
        updateSmoothedMouse(fbMX, fbMY);
        float lmx = toLogicalX(fbMX, sw);
        float lmy = toLogicalY(fbMY, sh);

        openAnim.update();

        float centerX = sw / 2f;
        float elementX = sw / 2f;

        FontObject titleFont = FontRegistry.SF_MEDIUM;
        DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm");
        String titleText = LocalTime.now().format(TIME_FMT);
        float titleH = renderer.measureText(titleFont, titleText, TITLE_SIZE).height;

        float totalGridH = TOP_ROW_H * 3f + ROW_GAP * 3f + BOT_ROW_H;
        float totalH  = titleH + TITLE_GAP + totalGridH;
        float elementY  = (sh - totalH) / 2f - 115;

        float pointerX = toLogicalX(smoothedMouseX, sw);
        float pointerY = toLogicalY(smoothedMouseY, sh);
        float headerX = elementX;
        float headerY = elementY + 46f;
        float targetParallaxX = 0f;
        float targetParallaxY = 0f;
        if (Float.isFinite(pointerX) && Float.isFinite(pointerY)) {
            float dx = pointerX - headerX;
            float dy = pointerY - headerY;
            double distance = Math.hypot((double) dx, (double) dy);
            float radius = 780f;
            float proximity = Math.max(0f, 1f - (float) (distance / radius));
            proximity = proximity * proximity * (3f - 2f * proximity);
            float normalizedX = Math.max(-1f, Math.min(1f, dx / 315f));
            float normalizedY = Math.max(-1f, Math.min(1f, dy / 315f));
            targetParallaxX = normalizedX * 8f * proximity;
            targetParallaxY = normalizedY * 6f * proximity;
        }
        if (!Float.isFinite(titleParallaxX) || !Float.isFinite(titleParallaxY)) {
            titleParallaxX = 0f;
            titleParallaxY = 0f;
        }
        titleParallaxX += (targetParallaxX - titleParallaxX) * 0.085f;
        titleParallaxY += (targetParallaxY - titleParallaxY) * 0.085f;

        targetBgZoom = BG_ZOOM_NORMAL;
        currentBgZoom += (targetBgZoom - currentBgZoom) * Math.min(1f, BG_ZOOM_SPEED * 0.016f);
        renderer.rect(0, 0, sw, sh, MonoColor.getColor(0, 0, 0, 255));
        drawBackground(renderer, sw, sh, 1, lmx, lmy);
        float transitionVignette = MenuVignette.BASE_AMOUNT;
        if (openingServerMenu) {
            float progress = (System.currentTimeMillis() - serverMenuTransitionStartMillis)
                    / 1000f / SERVER_MENU_TRANSITION_DURATION;
            transitionVignette = Math.max(transitionVignette, MenuVignette.smooth(progress));
        }
        if (vignetteRevealStartMillis != 0L) {
            float progress = (System.currentTimeMillis() - vignetteRevealStartMillis) / 1000f / VIGNETTE_REVEAL_DURATION;
            transitionVignette = Math.max(transitionVignette, 1f - MenuVignette.smooth(progress));
            if (progress >= 1f) vignetteRevealStartMillis = 0L;
        }
        menuParticles.render(renderer, sw, sh, fbMX, fbMY);
        if (openingServerMenu && transitionVignette >= 0.999f) {

            serverMenuVignetteFrameRendered = true;
        }
        float t = openAnim.get();
        currentMenuScale = 1.25f;
        currentOffsetY = (1f - t) * -20f;

        float serverMenuContentAlpha = 1f;
        if (openingServerMenu) {
            float progress = (System.currentTimeMillis() - serverMenuTransitionStartMillis)
                    / 1000f / SERVER_MENU_TRANSITION_DURATION;
            serverMenuContentAlpha = 1f - MenuVignette.smooth(progress);
        }
        float mainMenuAlpha = t * Math.max(0f, serverMenuContentAlpha);
        renderer.pushAlpha(mainMenuAlpha);
        updateButtonTranslations();

        java.time.LocalDateTime nowDt = java.time.LocalDateTime.now();
        boolean ruLang = settingsWindow.getSelectedLangMode() == 0;
        java.util.Locale dateLoc = java.util.Locale.ENGLISH;
        String hhmm = nowDt.format(java.time.format.DateTimeFormatter.ofPattern("HH:mm"));
        String dayName = nowDt.getDayOfWeek().getDisplayName(java.time.format.TextStyle.FULL, dateLoc);
        if (!dayName.isEmpty()) dayName = Character.toUpperCase(dayName.charAt(0)) + dayName.substring(1);
        String todayLine = "Today - " + hhmm + ", " + dayName;

        float titleP = introProgress(0);
        float titleFall = (1f - titleP) * -INTRO_TITLE_DROP;
        renderer.pushAlpha(titleP);
        renderer.pushTranslation(0f, titleFall);
        if (false) {
            renderer.textCenter(FontRegistry.OUT_MED, elementX, elementY + 66, 52,
                    "old", -1);
        }



        int themeRgb = vesence.renderengine.render.Renderer2D.ColorUtil.getClientColor();
        String themeCode = ColorFormat.color(themeRgb >> 16 & 0xFF, themeRgb >> 8 & 0xFF, themeRgb & 0xFF);
        renderer.textCenter(FontRegistry.OUT_MED, elementX, elementY + 145, 45,
                t("Welcome to " + themeCode +
                        "RealClient" + ColorFormat.reset(), "Welcome to " + themeCode +
                        "RealClient" + ColorFormat.reset()), ColorUtil.multBright(MonoColor.getColor(themeRgb >> 16 & 0xFF, themeRgb >> 8 & 0xFF, themeRgb & 0xFF, 255), 0.78f));

        renderer.popTransform();
        if (false) renderer.textCenter(FontRegistry.OUT_MED, elementX, elementY + 175, 39,
                t("Ready to start?", "Let's begin?"), ColorUtil.replAlpha(-1, 150));
        renderer.popAlpha();

        uniformExpandedH = COMPACT_H;
        float titleOffset = 0f;

        int fbW = mc.getWindow().getFramebufferWidth();
        int fbH = mc.getWindow().getFramebufferHeight();
        double guiScale = (double) fbW / sw;

        renderer.pushScale(currentMenuScale, centerX, sh / 2f);

        float scaleCenterY = sh / 2f;
        float menuScale = currentMenuScale;

        renderer.pushTranslation(0, currentOffsetY);

        float totalGridW = GRID_COLS * BTN_W + (GRID_COLS - 1) * COL_GAP;
        float gridStartX = centerX - totalGridW / 2f;
        float gridStartY = sh / 2f - totalGridH / 2f  + 35;
        float time2 = (System.currentTimeMillis() - rainStartMillis) / 1000f;

        float[] colShift = new float[(int) GRID_COLS];
        float maxButtonBottom = 0;
        float fullW = GRID_COLS * BTN_W + (GRID_COLS - 1) * COL_GAP;
        float bottomRowY = gridStartY + TOP_ROW_H * 3f + ROW_GAP * 3f;
        float bottomRowW = BOTTOM_BTN_W * 2f + COL_GAP;
        float bottomRowX = centerX - bottomRowW / 2f;

        for (int i = 0; i < buttons.size(); i++) {
            Button btn = buttons.get(i);
            btn.w = buttonWidth(i);

            if (i <= 2) {
                btn.x = gridStartX;
                btn.y = gridStartY + i * (TOP_ROW_H + ROW_GAP);
            } else {
                btn.x = i == 3 ? bottomRowX : bottomRowX + BOTTOM_BTN_W + COL_GAP;
                btn.y = bottomRowY;
            }

            float introP = introProgress(4 + i);
            float btnAlpha = introP;
            float btnOffsetY = (1f - introP) * INTRO_Y_SLIDE;

            float bx = btn.x;
            float by = btn.y + btnOffsetY;

            float currentBtnW = btn.w;
            float currentBtnH = buttonHeight(i);

            maxButtonBottom = Math.max(maxButtonBottom, btn.y + currentBtnH);

            boolean hovered = introP >= 0.999f && lmx >= bx && lmx <= bx + currentBtnW
                    && lmy >= by && lmy <= by + currentBtnH;

            btn.hoverAnim.update();
            btn.hoverAnim.run(hovered ? 1.0 : 0.0, 0.35, Easings.CUBIC_OUT);

            float hT = btn.hoverAnim.get();

            btn.pressAnim.update();
            btn.pressAnim.run(mouseDown && pressedIndex == i ? 1.0 : 0.0,
                    mouseDown && pressedIndex == i ? 0.10 : 0.24,
                    mouseDown && pressedIndex == i ? Easings.CUBIC_OUT : Easings.SINE_OUT);
            float pressT = btn.pressAnim.get();

            float bw = currentBtnW;
            float bh = currentBtnH;
            float drawX = bx;
            float drawY = by;

            renderer.pushAlpha(btnAlpha);
            float buttonRADIUS = 9;
            boolean isQuit = i == 4;
            String displayName = btn.name;
            renderer.blur(bx, by, bw, bh, 15, buttonRADIUS, 1);
            if (i == 4) {
                renderer.rect(bx, by, bw, bh, buttonRADIUS, MonoColor.getColor(183,49,49, 125));
            } else {
                renderer.rect(bx, by, bw, bh, buttonRADIUS, MonoColor.getColor(0,0,0, 100));
            }

            int hoverAlpha = Math.round((25 * hT + 8f * pressT) * btnAlpha);
            if (hoverAlpha > 0) {
                renderer.rect(bx, by, bw, bh, buttonRADIUS,
                        MonoColor.getColor(255, 255, 255, hoverAlpha));
            }
            if (btn.rippleStartMillis != 0L) {
                float rippleT = (System.currentTimeMillis() - btn.rippleStartMillis)
                        / 1000f / BUTTON_RIPPLE_DURATION;
                if (rippleT >= 1f) {
                    btn.rippleStartMillis = 0L;
                } else if (rippleT >= 0f) {
                    float eased = 1f - (float) Math.pow(1f - rippleT, 3.0);
                    float fade = (1f - rippleT) * (1f - rippleT);
                    float originX = Math.max(bx, Math.min(bx + bw, bx + btn.rippleOriginX));
                    float originY = Math.max(by, Math.min(by + bh, by + btn.rippleOriginY));
                    float farX = Math.max(originX - bx, bx + bw - originX);
                    float farY = Math.max(originY - by, by + bh - originY);
                    float maxRadius = (float) Math.hypot(farX, farY);
                    float radius = Math.max(1f, maxRadius * eased);
                    int waveAlpha = Math.round(38f * fade * btnAlpha);
                    int coreAlpha = Math.round(18f * fade * btnAlpha);

                    renderer.pushClipRect(bx + 1f, by + 1f, bw - 2f, bh - 2f);
                    renderer.rect(originX - radius, originY - radius, radius * 2f, radius * 2f, radius,
                            MonoColor.getColor(255, 255, 255, waveAlpha));
                    float coreRadius = radius * 0.62f;
                    renderer.rect(originX - coreRadius, originY - coreRadius,
                            coreRadius * 2f, coreRadius * 2f, coreRadius,
                            MonoColor.getColor(255, 255, 255, coreAlpha));
                    renderer.popClipRect();
                }
            }

            int nameColor = ColorUtil.overCol(
                    isQuit ? MonoColor.getColor(220, 120, 120, 220) : MENU_TEXT_GRAY,
                    MENU_TEXT_WHITE,
                    hT);
            String displayIcon = btn.icon;
            if (i == 4) displayName = t("Выход из игры", "Quit");

            float textSize = 24.5f;
            float iconSize = 21f;
            float iconGap = 5;
            float textWidth = renderer.measureText(FontRegistry.OUT_MED, displayName, textSize).width;
            float iconWidth = renderer.measureText(FontRegistry.MON, displayIcon, iconSize).width;
            float groupWidth = iconWidth + iconGap + textWidth;
            float groupX = bx + (bw - groupWidth) / 2f;
            float textY = drawY + bh / 2f + textSize * 0.36f - 3;
            renderer.text(FontRegistry.MON, groupX, textY, iconSize, displayIcon, nameColor);
            renderer.text(FontRegistry.OUT_MED, groupX + iconWidth + iconGap, textY, textSize, displayName, nameColor);

            renderer.popAlpha();
        }

        float bottomDividerAlpha = Math.min(introProgress(7), introProgress(8));
        if (bottomDividerAlpha > 0.01f) {
            renderer.rect(bottomRowX + BOTTOM_BTN_W + COL_GAP * 0.5f - 0.5f,
                    bottomRowY + 11f, 1f, BOT_ROW_H - 22f,
                    MonoColor.getColor(255, 255, 255, Math.round(38f * bottomDividerAlpha)));
        }

        renderMenuDate(renderer, centerX, maxButtonBottom);

        if (!accountSwitcher.isOpen()) {
            settingsWindow.renderWindow(renderer, sw, sh, lmx, lmy, centerX);
        }
        renderer.popTransform();
        renderer.popTransform();

        renderLanguageSwitcher(renderer, sw, fbMX, fbMY);

        {
            float vanillaScale = currentMenuScale;
            vanillaBtnW = VANILLA_BTN_W * vanillaScale;
            vanillaBtnH = VANILLA_BTN_H * vanillaScale;
            vanillaBtnX = VANILLA_BTN_PAD;
            vanillaBtnY = sh - vanillaBtnH - VANILLA_BTN_PAD;
            boolean vanillaHovered = fbMX >= vanillaBtnX && fbMX <= vanillaBtnX + vanillaBtnW
                    && fbMY >= vanillaBtnY && fbMY <= vanillaBtnY + vanillaBtnH;
            float vanillaRenderX = vanillaBtnX / vanillaScale;
            float vanillaRenderY = vanillaBtnY / vanillaScale;
            renderer.pushScale(vanillaScale, 0f, 0f);
            vanillaHoverAnim.update();
            vanillaHoverAnim.run(vanillaHovered ? 1.0 : 0.0, 0.35, Easings.CUBIC_OUT);
            float vanillaHover = vanillaHoverAnim.get();
            vanillaPressAnim.update();
            vanillaPressAnim.run(mouseDown && vanillaBtnPressed ? 1.0 : 0.0,
                    mouseDown && vanillaBtnPressed ? 0.10 : 0.24,
                    mouseDown && vanillaBtnPressed ? Easings.CUBIC_OUT : Easings.SINE_OUT);
            float vanillaPress = vanillaPressAnim.get();
            float vanillaRadius = 9f;
            int vanillaText = ColorUtil.overCol(MENU_TEXT_GRAY, MENU_TEXT_WHITE, vanillaHover);
            renderer.blur(vanillaRenderX, vanillaRenderY, VANILLA_BTN_W, VANILLA_BTN_H, 15, vanillaRadius, 1);
            renderer.rect(vanillaRenderX, vanillaRenderY, VANILLA_BTN_W, VANILLA_BTN_H, vanillaRadius,
                    MonoColor.getColor(0, 0, 0, 100));
            int vanillaHoverAlpha = Math.round(25f * vanillaHover + 8f * vanillaPress);
            if (vanillaHoverAlpha > 0) {
                renderer.rect(vanillaRenderX, vanillaRenderY, VANILLA_BTN_W, VANILLA_BTN_H, vanillaRadius,
                        MonoColor.getColor(255, 255, 255, vanillaHoverAlpha));
            }
            if (vanillaRippleStartMillis != 0L) {
                float rippleT = (System.currentTimeMillis() - vanillaRippleStartMillis)
                        / 1000f / BUTTON_RIPPLE_DURATION;
                if (rippleT >= 1f) {
                    vanillaRippleStartMillis = 0L;
                } else if (rippleT >= 0f) {
                    float eased = 1f - (float) Math.pow(1f - rippleT, 3.0);
                    float fade = (1f - rippleT) * (1f - rippleT);
                    float originX = Math.max(vanillaBtnX,
                            Math.min(vanillaBtnX + vanillaBtnW, vanillaRippleOriginX)) / vanillaScale;
                    float originY = Math.max(vanillaBtnY,
                            Math.min(vanillaBtnY + vanillaBtnH, vanillaRippleOriginY)) / vanillaScale;
                    float farX = Math.max(originX - vanillaRenderX,
                            vanillaRenderX + VANILLA_BTN_W - originX);
                    float farY = Math.max(originY - vanillaRenderY,
                            vanillaRenderY + VANILLA_BTN_H - originY);
                    float radius = Math.max(1f, (float) Math.hypot(farX, farY) * eased);
                    int waveAlpha = Math.round(38f * fade);
                    int coreAlpha = Math.round(18f * fade);

                    renderer.pushClipRect(vanillaRenderX + 1f, vanillaRenderY + 1f,
                            VANILLA_BTN_W - 2f, VANILLA_BTN_H - 2f);
                    renderer.rect(originX - radius, originY - radius, radius * 2f, radius * 2f,
                            radius, MonoColor.getColor(255, 255, 255, waveAlpha));
                    float coreRadius = radius * 0.62f;
                    renderer.rect(originX - coreRadius, originY - coreRadius,
                            coreRadius * 2f, coreRadius * 2f, coreRadius,
                            MonoColor.getColor(255, 255, 255, coreAlpha));
                    renderer.popClipRect();
                }
            }
            String vanillaName = t("Обычное меню", "Default Menu");
            float vanillaTextSize = 24.5f;
            float vanillaIconSize = 21f;
            float vanillaGap = 4;
            float vanillaTextWidth = renderer.measureText(FontRegistry.OUT_MED, vanillaName, vanillaTextSize).width;
            float vanillaIconWidth = renderer.measureText(FontRegistry.MON, "x", vanillaIconSize).width;
            float vanillaGroupWidth = vanillaIconWidth + vanillaGap + vanillaTextWidth;
            float vanillaGroupX = vanillaRenderX + (VANILLA_BTN_W - vanillaGroupWidth) / 2f;
            float vanillaTextY = vanillaRenderY + VANILLA_BTN_H / 2f + vanillaTextSize * 0.36f - 2.5f;
            renderer.text(FontRegistry.MON, vanillaGroupX, vanillaTextY, vanillaIconSize, "x", vanillaText);
            renderer.text(FontRegistry.OUT_MED, vanillaGroupX + vanillaIconWidth + vanillaGap,
                    vanillaTextY, vanillaTextSize, vanillaName, vanillaText);
            renderer.popTransform();
        }

        renderer.popAlpha();
        accountSwitcher.setRussian(settingsWindow.getSelectedLangMode() == 0);
        float altDim = accountSwitcher.getSlide();
        if (altDim > 0.001f) {

            renderer.flush();
            FrameBlurCache.invalidateSourceSnapshot();
            renderer.blur(0, 0, sw, sh, 18, 0, altDim);
            renderer.rect(0, 0, sw, sh, MonoColor.getColor(0, 0, 0, Math.round(150 * altDim)));

            renderer.flush();
            FrameBlurCache.invalidateSourceSnapshot();
        }
        accountSwitcher.render(renderer, sw, sh, fbMX, fbMY);
    }

    private void renderDevBlogsPanel(Renderer2D renderer, int sw, int sh, float progress) {
        if (progress <= 0.002f) return;

        float panelW = Math.min(DEV_BLOGS_PANEL_W, sw - 34f);
        float panelH = Math.min(DEV_BLOGS_PANEL_H, sh - 28f);
        float panelX = (sw - panelW) * 0.5f;
        float panelTargetY = (sh - panelH) * 0.5f;
        float panelY = panelTargetY + (1f - progress) * 70f;

        int panelColor = MonoColor.getColor(18, 24, 25, 224);
        int headerColor = MonoColor.getColor(242, 246, 248, 238);
        int mutedColor = MonoColor.getColor(164, 174, 178, 175);
        int blueColor = MonoColor.getColor(172, 213, 255, 245);
        int greenColor = ColorUtil.getColor(145, 242, 168, 245);
        int yellowColor = ColorUtil.getColor(255, 229, 133, 245);
        int redColor = ColorUtil.getColor(255, 106, 106, 245);

        renderer.pushAlpha(progress);
        renderer.blur(panelX, panelY, panelW, panelH, 18f, DEV_BLOGS_PANEL_RADIUS, 0.85f);
        renderer.rect(panelX, panelY, panelW, panelH, DEV_BLOGS_PANEL_RADIUS, panelColor);

        float left = panelX + 16f;
        float headerY = panelY + 27f;
        renderer.text(FontRegistry.OUT_MED, left, headerY, 12.5f, "RealClient", blueColor);
        float headerOffset = renderer.measureText(FontRegistry.OUT_MED, "RealClient", 12.5f).width;
        renderer.text(FontRegistry.OUT_MED, left + headerOffset + 6f, headerY, 12.5f,
                "> Main Menu >", headerColor);
        float devlogHeaderX = left + headerOffset + 78f;
        renderer.text(FontRegistry.MON, devlogHeaderX, headerY, 12f, "*", blueColor);
        renderer.text(FontRegistry.OUT_MED, devlogHeaderX + 13f, headerY, 12.5f,
                "Devlogs", headerColor);

        float codeX = panelX + panelW - 35f;
        renderer.rect(codeX - 2f, panelY + 10f, 24f, 23f, 5f,
                MonoColor.getColor(112, 125, 137, 155));
        renderer.textCenter(FontRegistry.MON, codeX + 10f, panelY + 26f, 13f, "</>", headerColor);
        renderer.rect(panelX + 1f, panelY + 47f, panelW - 2f, 1f,
                MonoColor.getColor(255, 255, 255, 30));

        renderer.pushRoundedClipRect(panelX + 1f, panelY + 48f, panelW - 2f, panelH - 49f,
                DEV_BLOGS_PANEL_RADIUS, DEV_BLOGS_PANEL_RADIUS,
                DEV_BLOGS_PANEL_RADIUS, DEV_BLOGS_PANEL_RADIUS);
        float y = panelY + 73f + devBlogsScroll;
        float itemSize = 13.5f;
        float descSize = 8.5f;
        float rowGap = 25f;

        renderer.text(FontRegistry.MON, left, y, itemSize, "*", blueColor);
        renderer.text(FontRegistry.OUT_MED, left + 14f, y, itemSize, "Devlogs", headerColor);
        renderer.text(FontRegistry.OUT_MED, left + 67f, y, itemSize, ">", mutedColor);
        renderer.text(FontRegistry.OUT_MED, left + 80f, y, itemSize, "+ Added Modules", greenColor);
        y += rowGap;

        renderer.text(FontRegistry.MON, left + 10f, y, itemSize, "o", headerColor);
        renderer.text(FontRegistry.OUT_MED, left + 25f, y, itemSize, "Auto Warden - PVE", headerColor);
        renderer.text(FontRegistry.OUT_MED, left + 25f, y + 12f, descSize,
                "EXPAND DESCRIPTION", mutedColor);
        y += rowGap + 3f;

        renderer.text(FontRegistry.MON, left + 10f, y, itemSize, "x", headerColor);
        renderer.text(FontRegistry.OUT_MED, left + 25f, y, itemSize, "Mace Exploit - Exploit", headerColor);
        renderer.text(FontRegistry.OUT_MED, left + 25f, y + 12f, descSize,
                "EXPAND DESCRIPTION", mutedColor);
        y += rowGap + 3f;

        renderer.text(FontRegistry.MON, left + 10f, y, itemSize, "x", headerColor);
        renderer.text(FontRegistry.OUT_MED, left + 25f, y, itemSize, "Sword Exploit - Exploit", headerColor);
        renderer.text(FontRegistry.OUT_MED, left + 25f, y + 12f, descSize,
                "EXPAND DESCRIPTION", mutedColor);
        y += rowGap + 12f;

        renderer.text(FontRegistry.MON, left, y, itemSize, "*", blueColor);
        renderer.text(FontRegistry.OUT_MED, left + 14f, y, itemSize, "Devlogs", headerColor);
        renderer.text(FontRegistry.OUT_MED, left + 67f, y, itemSize, ">", mutedColor);
        renderer.text(FontRegistry.OUT_MED, left + 80f, y, itemSize, "Changed Modules", yellowColor);
        y += rowGap;

        renderer.text(FontRegistry.MON, left + 10f, y, itemSize, "x", headerColor);
        renderer.text(FontRegistry.OUT_MED, left + 25f, y, itemSize,
                "AttackAura - Bypass (FunTime, Spooky, RW)", headerColor);
        y += rowGap;
        renderer.text(FontRegistry.MON, left + 10f, y, itemSize, ">>", headerColor);
        renderer.text(FontRegistry.OUT_MED, left + 25f, y, itemSize, "Sprint - FIX Reset", headerColor);
        y += rowGap;
        renderer.text(FontRegistry.MON, left + 10f, y, itemSize, "o", headerColor);
        renderer.text(FontRegistry.OUT_MED, left + 25f, y, itemSize,
                "TargetESP - Target Visualization", headerColor);
        y += rowGap + 12f;

        renderer.popClipRect();

        float scrollTrackY = panelY + 80f;
        float scrollTrackH = panelH - 103f;
        renderer.rect(panelX + panelW - 9f, scrollTrackY, 3f, scrollTrackH, 1.5f,
                MonoColor.getColor(255, 255, 255, 24));
        renderer.rect(panelX + panelW - 9f, scrollTrackY + 2f, 3f,
                Math.min(99f, scrollTrackH), 1.5f,
                MonoColor.getColor(215, 225, 230, 205));
        renderer.popAlpha();
    }

    private void renderSocialLinks(Renderer2D renderer, float centerX, float buttonsBottom, float mouseX, float mouseY) {
        String telegram = "Telegram";
        String site = "Site";
        String devBlogs = "DevBlogs";
        float size = 24f;
        float separatorW = 1f;
        float separatorGap = 17f;
        telegramW = renderer.measureText(FontRegistry.OUT_MED, telegram, size).width;
        siteW = renderer.measureText(FontRegistry.OUT_MED, site, size).width;
        devBlogsW = renderer.measureText(FontRegistry.OUT_MED, devBlogs, size).width;
        float totalW = telegramW + siteW + devBlogsW + separatorW * 2 + separatorGap * 4;
        float startX = centerX - totalW / 2f;
        socialLinksY = buttonsBottom + 7f;
        socialLinksH = 31f;
        telegramX = startX;
        float separator1X = telegramX + telegramW + separatorGap;
        siteX = separator1X + separatorW + separatorGap;
        float separator2X = siteX + siteW + separatorGap;
        devBlogsX = separator2X + separatorW + separatorGap;

        boolean telegramHovered = mouseX >= telegramX && mouseX <= telegramX + telegramW
                && mouseY >= socialLinksY && mouseY <= socialLinksY + socialLinksH;
        boolean siteHovered = mouseX >= siteX && mouseX <= siteX + siteW
                && mouseY >= socialLinksY && mouseY <= socialLinksY + socialLinksH;
        boolean devBlogsHovered = mouseX >= devBlogsX && mouseX <= devBlogsX + devBlogsW
                && mouseY >= socialLinksY && mouseY <= socialLinksY + socialLinksH;
        telegramHover.update(); telegramHover.run(telegramHovered ? 1.0 : 0.0, 0.18, Easings.CUBIC_OUT);
        siteHover.update(); siteHover.run(siteHovered ? 1.0 : 0.0, 0.18, Easings.CUBIC_OUT);
        devBlogsHover.update(); devBlogsHover.run(devBlogsHovered ? 1.0 : 0.0, 0.18, Easings.CUBIC_OUT);

        float intro = introProgress(11);
        renderer.pushAlpha(intro);
        renderer.pushTranslation(0f, (1f - intro) * INTRO_Y_SLIDE);
        int muted = MENU_TEXT_GRAY;
        int accent = MENU_TEXT_WHITE;
        float baseY = socialLinksY + 20f;

        float separatorY = baseY - 10f;
        float separatorH = 14f;
        renderer.text(FontRegistry.OUT_MED, telegramX, baseY, size, telegram,
                ColorUtil.overCol(muted, accent, (float) telegramHover.get()));
        renderer.rect(separator1X, separatorY, separatorW, separatorH, 0, MonoColor.getColor(255, 255, 255, 35));
        renderer.text(FontRegistry.OUT_MED, siteX, baseY, size, site,
                ColorUtil.overCol(muted, accent, (float) siteHover.get()));
        renderer.rect(separator2X, separatorY, separatorW, separatorH, 0, MonoColor.getColor(255, 255, 255, 35));
        renderer.text(FontRegistry.OUT_MED, devBlogsX, baseY, size, devBlogs,
                ColorUtil.overCol(muted, accent, (float) devBlogsHover.get()));
        renderer.popTransform();
        renderer.popAlpha();
    }

    private void renderMenuDate(Renderer2D renderer, float centerX, float buttonsBottom) {
        java.time.LocalDateTime now = java.time.LocalDateTime.now();
        boolean ru = settingsWindow.getSelectedLangMode() == 0;
        java.util.Locale locale = java.util.Locale.ENGLISH;
        String day = now.getDayOfWeek().getDisplayName(java.time.format.TextStyle.FULL, locale);
        if (!day.isEmpty()) day = Character.toUpperCase(day.charAt(0)) + day.substring(1);
        String line = "Today - "
                + now.format(java.time.format.DateTimeFormatter.ofPattern("HH:mm")) + ", " + day;
        float intro = introProgress(12);
        renderer.pushAlpha(intro);
        renderer.pushTranslation(0f, (1f - intro) * INTRO_Y_SLIDE);
        renderer.textCenter(FontRegistry.OUT_MED, centerX, buttonsBottom + 52f, 24f, line,
                ColorUtil.replAlpha(MENU_TEXT_GRAY, 225));
        renderer.popTransform();
        renderer.popAlpha();
    }

    private void renderLanguageSwitcher(Renderer2D renderer, int sw, float mouseX, float mouseY) {

        float flagW = 38f, flagH = 26f, gap = 7f;
        float groupW = flagW * 2f + gap;
        langFlagX = sw - 30f - groupW;
        langFlagY = 30f;
        langFlagW = flagW;
        langFlagH = flagH;
        langFlagGap = gap;
        boolean ru = settingsWindow.getSelectedLangMode() == 0;
        float ukX = langFlagX + flagW + gap;
        boolean ruHover = mouseX >= langFlagX && mouseX <= langFlagX + flagW && mouseY >= langFlagY && mouseY <= langFlagY + flagH;
        boolean ukHover = mouseX >= ukX && mouseX <= ukX + flagW && mouseY >= langFlagY && mouseY <= langFlagY + flagH;

        drawMenuShadow(renderer, langFlagX - 5, langFlagY - 5, groupW + 10, flagH + 10, 8);
        renderer.rect(langFlagX - 5, langFlagY - 5, groupW + 10, flagH + 10, 8, MonoColor.getColor(0, 0, 0, 100));
        int ruAlpha = ru ? 255 : (ruHover ? 205 : 125);
        int ukAlpha = !ru ? 255 : (ukHover ? 205 : 125);
        renderer.drawImage(RU_FLAG_TEXTURE, langFlagX, langFlagY, flagW, flagH,
                ColorUtil.replAlpha(-1, ruAlpha), false, 4);
        renderer.drawImage(UK_FLAG_TEXTURE, ukX, langFlagY, flagW, flagH,
                ColorUtil.replAlpha(-1, ukAlpha), false, 4);
    }

    private static void openSocialLink(String url) {
        try {
            Util.getOperatingSystem().open(url);
        } catch (Throwable error) {
            System.err.println("[RealClient] Could not open link: " + error.getMessage());
        }
    }

    private void updateSmoothedMouse(float targetX, float targetY) {
        if (!Float.isFinite(targetX) || !Float.isFinite(targetY)) {
            return;
        }
        if (!Float.isFinite(smoothedMouseX) || !Float.isFinite(smoothedMouseY)) {
            smoothedMouseX = targetX;
            smoothedMouseY = targetY;
            return;
        }

        float smoothing = 0.12f;
        smoothedMouseX += (targetX - smoothedMouseX) * smoothing;
        smoothedMouseY += (targetY - smoothedMouseY) * smoothing;
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float deltaTicks) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || mc.getWindow() == null || !Vesence.isModInitialized()) {
            context.fill(0, 0, this.width, this.height, 0xFF000000);
            return;
        }

        int width = mc.getWindow().getFramebufferWidth();
        int height = mc.getWindow().getFramebufferHeight();
        if (width <= 0 || height <= 0) return;

        GlState.Snapshot snapshot = GlState.push();
        try {
            MainFramebufferBridge.bind(mc);

            Vesence.ensureRendererInitialized();
            Renderer2D renderer = Vesence.getRenderer();
            if (renderer != null) {
                renderer.begin(width, height);
                try {
                    FrameBlurCache.invalidateSourceSnapshot();
                    renderVesence(renderer, width, height, mc);
                } finally {
                    renderer.end();
                }
            }
        } catch (Exception e) {
            System.err.println("[RealClient] MainScreen render error: " + e.getMessage());
        } finally {
            GlState.pop(snapshot);
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (!openingServerMenu || serverMenuTransitionQueued || !serverMenuVignetteFrameRendered) return;
        serverMenuTransitionQueued = true;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc != null && mc.currentScreen == this) {
            mc.setScreen(new vesence.ui.MultiplayerScreen(this)
                    .setRussian(settingsWindow.getSelectedLangMode() == 0));
        }
    }

    @Override
    public boolean mouseClicked(net.minecraft.client.gui.Click click, boolean bl) {
        if (openingServerMenu) return true;
        if (click.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            mouseDown = true;
            MinecraftClient mc = MinecraftClient.getInstance();
            double scale = mc != null && mc.getWindow() != null
                    ? (double) mc.getWindow().getFramebufferWidth() / mc.getWindow().getScaledWidth()
                    : 1.0;
            int fbX = (int)(click.x() * scale);
            int fbY = (int)(click.y() * scale);
            int fbW = mc.getWindow().getFramebufferWidth();
            int fbH = mc.getWindow().getFramebufferHeight();
            int sw = mc.getWindow().getScaledWidth();
            int sh = mc.getWindow().getScaledHeight();
            float lx = toLogicalX(fbX, fbW);
            float ly = toLogicalY(fbY, fbH);
            double[] clickCursorX = new double[1];
            double[] clickCursorY = new double[1];
            GLFW.glfwGetCursorPos(mc.getWindow().getHandle(), clickCursorX, clickCursorY);
            float particleClickX = (float) (clickCursorX[0]
                    * ((double) mc.getWindow().getFramebufferWidth() / mc.getWindow().getWidth()));
            float particleClickY = (float) (clickCursorY[0]
                    * ((double) mc.getWindow().getFramebufferHeight() / mc.getWindow().getHeight()));
            menuParticles.burst(particleClickX, particleClickY);
            if (accountSwitcher.click(fbX, fbY, fbW, fbH)) return true;

            if (!settingsWindow.isOpen() && !accountSwitcher.isOpen()) {
                if (fbX >= vanillaBtnX && fbX <= vanillaBtnX + vanillaBtnW
                        && fbY >= vanillaBtnY && fbY <= vanillaBtnY + vanillaBtnH) {
                    vanillaBtnPressed = true;
                    vanillaRippleOriginX = fbX;
                    vanillaRippleOriginY = fbY;
                    vanillaRippleStartMillis = System.currentTimeMillis();
                    return true;
                }

                if (fbY >= langFlagY && fbY <= langFlagY + langFlagH) {
                    float ruX = langFlagX;
                    float ukX = langFlagX + langFlagW + langFlagGap;
                    if (fbX >= ruX && fbX <= ruX + langFlagW) {
                        settingsWindow.setSelectedLangMode(0);
                        return true;
                    }
                    if (fbX >= ukX && fbX <= ukX + langFlagW) {
                        settingsWindow.setSelectedLangMode(1);
                        return true;
                    }
                }
                for (int i = 0; i < buttons.size(); i++) {
                    Button btn = buttons.get(i);
                    if (lx >= btn.x && lx <= btn.x + btn.w
                            && ly >= btn.y && ly <= btn.y + buttonHeight(i)) {
                        pressedIndex = i;
                        btn.rippleOriginX = lx - btn.x;
                        btn.rippleOriginY = ly - btn.y;
                        btn.rippleStartMillis = System.currentTimeMillis();
                        return true;
                    }
                }
            }
            if (settingsWindow.clickWindow(lx, ly, fbW, fbH)) return true;
        }

        return super.mouseClicked(click, bl);
    }

    @Override
    public boolean mouseReleased(net.minecraft.client.gui.Click click) {
        if (click.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            MinecraftClient mc = MinecraftClient.getInstance();
            double scale = mc != null && mc.getWindow() != null
                    ? (double) mc.getWindow().getFramebufferWidth() / mc.getWindow().getScaledWidth()
                    : 1.0;
            int fbX = (int)(click.x() * scale);
            int fbY = (int)(click.y() * scale);
            int fbW = mc.getWindow().getFramebufferWidth();
            int fbH = mc.getWindow().getFramebufferHeight();
            float lx = toLogicalX(fbX, fbW);
            float ly = toLogicalY(fbY, fbH);

            if (pressedIndex >= 0 && pressedIndex < buttons.size()) {
                Button btn = buttons.get(pressedIndex);
                if (lx >= btn.x && lx <= btn.x + btn.w
                        && ly >= btn.y && ly <= btn.y + buttonHeight(pressedIndex)) {
                    btn.action.run();
                }
            }
            if (vanillaBtnPressed
                    && fbX >= vanillaBtnX && fbX <= vanillaBtnX + vanillaBtnW
                    && fbY >= vanillaBtnY && fbY <= vanillaBtnY + vanillaBtnH) {
                MainScreenHelper.allowVanillaMenuChain();
                stopMenuMusic();
                mc.setScreen(new TitleScreen());
            }
            settingsWindow.release(lx, ly, fbW, fbH);
            accountSwitcher.release();
            mouseDown = false;
            pressedIndex = -1;
            vanillaBtnPressed = false;
        }
        return super.mouseReleased(click);
    }

    @Override
    public boolean charTyped(CharInput input) {
        if (accountSwitcher.isOpen()) {
            return accountSwitcher.charTyped(input);
        }
        return super.charTyped(input);
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        if (input.key() == GLFW.GLFW_KEY_ESCAPE) {
            if (accountSwitcher.isOpen()) {
                accountSwitcher.close();
                return true;
            }
            if (settingsWindow.keyPressed(input.key())) return true;
        }
        if (accountSwitcher.isOpen()) {
            return accountSwitcher.keyPressed(input.key());
        }
        return false;
    }

    @Override
    public boolean shouldCloseOnEsc() {
        if (accountSwitcher.isOpen()) return false;
        return settingsWindow.shouldCloseOnEsc();
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (accountSwitcher.isOpen()) {
            accountSwitcher.scroll(verticalAmount);
            return true;
        }
        if (settingsWindow.isOpen()) {
            settingsWindow.scrollWindow(verticalAmount);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float deltaTicks) {
    }
}
