package realclient.module.impl.visuals.elements.simple;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ChatScreen;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.module.api.setting.impl.ModeSetting;
import realclient.module.impl.visuals.HudElement;
import realclient.module.impl.visuals.elements.LyricsProvider;
import realclient.module.impl.visuals.elements.MusicHudData;
import realclient.renderengine.render.Renderer2D;
import realclient.utils.render.ColorUtil;
import realclient.utils.render.math.animation.anim.util.Easings;
import realclient.utils.render.text.FontObject;
import realclient.utils.render.text.FontRegistry;

/**
 * Minimal music player in the style of the other HUD pills: one pill with the cover, title, artist and a thin
 * progress line, and (optionally) a second pill with the current and the next line of the song.
 */
@Environment(EnvType.CLIENT)
public final class SimpleMusicHudElement extends HudElement {
    private static final float PILL_H = 58f;
    private static final float LYRICS_H = 62f;
    private static final float GAP = 8f;
    private static final float WIDTH = 250f;
    private static final float ART = 40f;
    private static final float PAD = 9f;
    private static final float TITLE_SIZE = 32f;
    private static final float ARTIST_SIZE = 27f;
    private static final float LYRIC_SIZE = 31f;
    private static final float NEXT_SIZE = 27f;

    private final BooleanSetting blurSetting = new BooleanSetting("Размытие", true);
    private final BooleanSetting lyricsSetting = new BooleanSetting("Текст песни", false)
            .description("Две строки текста по времени песни (lrclib.net: отправляются название, исполнитель и длина трека)");
    private final ModeSetting backgroundEffect = new ModeSetting("Фон", "Размытие",
            "Размытие", "Жидкое стекло");
    private final SimpleHudSettingsPopup settingsPopup = new SimpleHudSettingsPopup();

    private String titleText = "";
    private String artistText = "";
    private long titleStarted;
    private long artistStarted;

    // smoothed song clock: the media session reports the position in coarse steps
    private String clockTrack = "";
    private double clockMs;
    private long clockNanos;
    private int shownLine = -2;
    private long lineChangedAt;
    private float progress;

    public SimpleMusicHudElement() {
        super("Music", 10f, 460f);
        addSetting(blurSetting);
        addSetting(lyricsSetting);
        addModeSetting(backgroundEffect);
        addSliderSetting(scaleSetting);
    }

    @Override
    public boolean usesLiquidGlass() {
        return backgroundEffect.is("Жидкое стекло") || realclient.module.impl.misc.ClickGui.isGlassStyle();}

    /** True when the lyrics pill is (or will be) shown; the editor frame and the layout use the same answer. */
    private boolean lyricsPillWanted() {
        if (!lyricsSetting.get()) return false;
        MusicHudData.Snapshot song = MusicHudData.get();
        if (!song.available()) return false;
        return LyricsProvider.get(song.trackKey(), song.title(), song.artist(), song.durationMs()).available();
    }

    private float totalHeight() {
        return PILL_H + (lyricsPillWanted() ? GAP + LYRICS_H : 0f);
    }

    @Override
    public void render(Renderer2D renderer, FontObject font, int screenWidth, int screenHeight, DrawContext ctx) {
        MusicHudData.Snapshot song = MusicHudData.get();
        boolean preview = MinecraftClient.getInstance().currentScreen instanceof ChatScreen;
        if (!song.available() && !preview) {
            return;
        }

        String title = song.available() ? song.title() : "Название композиции";
        String artist = song.available() && song.artist() != null && !song.artist().isBlank()
                ? song.artist() : "Исполнитель";

        drawPill(renderer, x, y, WIDTH, PILL_H, 15f);

        float artX = x + PAD;
        float artY = y + (PILL_H - ART) / 2f - 2f;
        if (song.artwork() != null) {
            renderer.drawImage(song.artwork(), artX, artY, ART, ART, -1, false, 11f);
        } else {
            renderer.rect(artX, artY, ART, ART, 11f, ColorUtil.multDark(ColorUtil.theme(110), 0.15f));
            renderer.textCenter(FontRegistry.MON, artX + ART * 0.5f, artY + ART * 0.68f, 30f, "♫",
                    ColorUtil.theme(255));
        }

        float textX = artX + ART + 10f;
        float textW = WIDTH - (textX - x) - 12f;
        drawScrollingText(renderer, title, textX, y + 25f, textW, TITLE_SIZE, ColorUtil.replAlpha(-1, 255), true);
        drawScrollingText(renderer, artist, textX, y + 45f, textW, ARTIST_SIZE, ColorUtil.replAlpha(-1, 150), false);

        float target = song.progress();
        progress += (target - progress) * 0.2f;
        if (Math.abs(target - progress) < 0.0005f) progress = target;
        float trackX = x + PAD + 4f;
        float trackW = WIDTH - (PAD + 4f) * 2f;
        float trackY = y + PILL_H - 8f;
        renderer.rect(trackX, trackY, trackW, 3f, 1.5f, ColorUtil.replAlpha(-1, 38));
        if (progress > 0.002f) {
            renderer.rect(trackX, trackY, Math.max(3f, trackW * progress), 3f, 1.5f,
                    ColorUtil.replAlpha(Renderer2D.ColorUtil.getClientColor(), 235));
        }

        if (lyricsSetting.get() && song.available()) {
            drawLyrics(renderer, song, y + PILL_H + GAP);
        }
    }

    private void drawPill(Renderer2D renderer, float px, float py, float w, float h, float radius) {
        drawSimpleBackground(renderer, backgroundEffect, px, py, w, h, radius, blurSetting.get(), 1f, 10f, 65f, 2f, 35f);
        renderer.rect(px, py, w, h, radius, ColorUtil.multDark(ColorUtil.theme(usesLiquidGlass() ? 75 : 135), 0.15f));
    }

    /** Song position that moves smoothly and only jumps when the player really seeks. */
    private double songClock(MusicHudData.Snapshot song) {
        long now = System.nanoTime();
        double reported = song.estimatedPositionMs();
        if (!song.trackKey().equals(clockTrack) || clockNanos == 0L) {
            clockTrack = song.trackKey();
            clockMs = reported;
            clockNanos = now;
            shownLine = -2;
            return clockMs;
        }
        double dt = (now - clockNanos) / 1.0E6;
        clockNanos = now;
        if (song.playing()) clockMs += Math.min(dt, 250.0);
        double drift = reported - clockMs;
        if (Math.abs(drift) > 1800.0) {
            clockMs = reported;
            shownLine = -2;
        } else {
            clockMs += drift * 0.03;
        }
        return clockMs;
    }

    private void drawLyrics(Renderer2D renderer, MusicHudData.Snapshot song, float topY) {
        LyricsProvider.Lyrics lyrics = LyricsProvider.get(song.trackKey(), song.title(), song.artist(), song.durationMs());
        if (!lyrics.available()) return;

        // the line is shown a little early: the player reports the position with a delay
        double clock = songClock(song) + 350.0;
        int index = lyrics.indexAt((long) clock);
        if (shownLine == -2) {
            shownLine = index;
            lineChangedAt = 0L;
        } else if (index > shownLine) {
            shownLine = index;
            lineChangedAt = System.currentTimeMillis();
        }
        drawPill(renderer, x, topY, WIDTH, LYRICS_H, 15f);

        float t = Math.min(1f, (System.currentTimeMillis() - lineChangedAt) / 260f);
        float ease = 1f - (1f - t) * (1f - t) * (1f - t);
        float maxW = WIDTH - PAD * 2f - 6f;
        int accent = ColorUtil.replAlpha(Renderer2D.ColorUtil.getClientColor(), 255);

        renderer.pushRoundedClipRect(x, topY, WIDTH, LYRICS_H, 15f, 15f, 15f, 15f);
        try {
            drawLyricLine(renderer, lyrics, shownLine, clock, topY + 26f - (1f - ease) * 8f, LYRIC_SIZE, maxW,
                    ColorUtil.overCol(ColorUtil.replAlpha(-1, 175), accent, ease), true);
            drawLyricLine(renderer, lyrics, shownLine + 1, clock, topY + 51f - (1f - ease) * 8f, NEXT_SIZE, maxW,
                    ColorUtil.replAlpha(-1, 135), false);
        } finally {
            renderer.popClipRect();
        }
    }

    /** A line longer than the pill slides to the left while it is sung, so the whole line can be read. */
    private void drawLyricLine(Renderer2D renderer, LyricsProvider.Lyrics lyrics, int index, double clock,
                               float baseline, float size, float maxW, int color, boolean sung) {
        if (index < 0 || index >= lyrics.lines().size()) return;
        String text = lyrics.lines().get(index).text();
        if (text.isBlank()) text = "♪";
        float textW = renderer.measureText(FontRegistry.OUT_MED, text, size).width;
        float left = x + (WIDTH - maxW) / 2f;
        renderer.pushClipRect(left, baseline - size - 4f, maxW, size + 10f);
        try {
            if (textW <= maxW) {
                renderer.text(FontRegistry.OUT_MED, x + (WIDTH - textW) / 2f, baseline, size, text, color);
            } else {
                float offset = 0f;
                if (sung) {
                    long start = lyrics.lines().get(index).timeMs();
                    long end = index + 1 < lyrics.lines().size() ? lyrics.lines().get(index + 1).timeMs() : start + 4000L;
                    double progress = (clock - start) / Math.max(800.0, (double) (end - start));
                    double scroll = Math.max(0.0, Math.min(1.0, (progress - 0.08) / 0.78));
                    offset = (float) ((textW - maxW) * scroll);
                }
                renderer.text(FontRegistry.OUT_MED, left - offset, baseline, size, text, color);
            }
        } finally {
            renderer.popClipRect();
        }
    }

    private static String fit(Renderer2D renderer, String text, float size, float maxW) {
        if (renderer.measureText(FontRegistry.OUT_MED, text, size).width <= maxW) return text;
        String cut = text;
        while (cut.length() > 1 && renderer.measureText(FontRegistry.OUT_MED, cut + "…", size).width > maxW) {
            cut = cut.substring(0, cut.length() - 1);
        }
        return cut + "…";
    }

    private void drawScrollingText(Renderer2D renderer, String text, float textX, float baseline,
                                   float width, float size, int color, boolean title) {
        String previous = title ? titleText : artistText;
        if (!text.equals(previous)) {
            if (title) {
                titleText = text;
                titleStarted = System.currentTimeMillis();
            } else {
                artistText = text;
                artistStarted = System.currentTimeMillis();
            }
        }
        float overflow = Math.max(0f, renderer.measureText(FontRegistry.OUT_MED, text, size).width - width);
        long elapsed = System.currentTimeMillis() - (title ? titleStarted : artistStarted);
        renderer.pushClipRect(textX, baseline - size - 3f, width, size + 8f);
        renderer.text(FontRegistry.OUT_MED, textX - marqueeOffset(overflow, elapsed), baseline, size, text, color);
        renderer.popClipRect();
    }

    private static float marqueeOffset(float overflow, long elapsed) {
        if (overflow <= 0f || elapsed < 700L) return 0f;
        float travel = overflow / 30f * 1000f;
        float time = (elapsed - 700L) % (1400f + travel * 2f);
        if (time < travel) return overflow * time / travel;
        if (time < travel + 700f) return overflow;
        if (time < travel * 2f + 700f) return overflow * (1f - (time - travel - 700f) / travel);
        return 0f;
    }

    @Override
    public float getWidth(Renderer2D renderer, FontObject font) {
        return WIDTH;
    }

    @Override
    public float getHeight(Renderer2D renderer, FontObject font) {
        return totalHeight();
    }

    @Override
    public boolean onEditorMousePress(double mouseX, double mouseY, int button,
                                      Renderer2D renderer, FontObject font, int screenWidth, int screenHeight) {
        return settingsPopup.onMousePress(this, mouseX, mouseY, button,
                renderer, font, screenWidth, screenHeight);
    }

    @Override
    public void updateEditorOverlay(double mouseX, double mouseY, boolean leftDown,
                                    int screenWidth, int screenHeight) {
        settingsPopup.update(mouseX, mouseY, leftDown, screenWidth, screenHeight, this);
    }

    @Override
    public void renderEditorOverlay(Renderer2D renderer, FontObject font, int screenWidth, int screenHeight,
                                    DrawContext context, double mouseX, double mouseY) {
        settingsPopup.render(renderer, this);
    }

    @Override
    public boolean hasEditorOverlay() {
        return settingsPopup.hasOverlay();
    }

    @Override
    public void closeEditorOverlay() {
        settingsPopup.close();
    }
}
