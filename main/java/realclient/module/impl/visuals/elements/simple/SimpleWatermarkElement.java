package realclient.module.impl.visuals.elements.simple;

import java.awt.Color;
import java.util.List;
import java.util.Locale;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import ru.fruzz.xtzprotect.sdk.profile.Profile;
import ru.zov.implement.features.modules.combat.killaura.util.ServerUtil;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.module.api.setting.impl.ModeSetting;
import realclient.module.api.setting.impl.MultiBooleanSetting;
import realclient.module.impl.visuals.HudElement;
import realclient.renderengine.render.Renderer2D;
import realclient.utils.render.ColorUtil;
import realclient.utils.render.FastFpsCounter;
import realclient.utils.render.GifTexture;
import realclient.utils.render.text.FontObject;
import realclient.utils.render.text.FontRegistry;
import realclient.utils.render.ttf.TtfFonts;

/**
 * Compact, independent stat pills.  This uses the same surfaces and background
 * modes as the Simple lists, while allowing every displayed field to be toggled.
 */
@Environment(EnvType.CLIENT)
public final class SimpleWatermarkElement extends HudElement {
    private static final float PILL_H = 44f;
    private static final float PILL_GAP = 12f;
    private static final float LOGO_PILL_SIZE = PILL_H;
    private static final float LOGO_PILL_GAP = 10f;
    private static final float PILL_PAD_X = 14f;
    private static final float ICON_SPACE = 23f;
    private static final float TEXT_SIZE = 34;

    private static final String LOGO = "Логотип";
    private static final String USERNAME = "Имя пользователя";
    private static final String UID = "UID пользователя";
    private static final String FPS = "Игровой FPS";
    private static final String PING = "Игровой пинг";
    private static final String TPS = "TPS Сервера";
    private static final String COORDS = "Координаты";
    private static final String BPS = "Скорость (BPS)";
    private static final String RAM = "Заполненная RAM";
    private static final String GPU = "Заполненный GPU";
    private static final String GIF_LOGO = "Гифка логотипа";
    private static final GifTexture WATERMARK_LOGO =
            GifTexture.of("assets/realclient/images/watermark-v.gif", 64);

    private final ModeSetting backgroundEffect = new ModeSetting("Фон", "Размытие",
            "Размытие", "Жидкое стекло");
    private final MultiBooleanSetting elements = new MultiBooleanSetting("Элементы",
            new BooleanSetting(LOGO, true),
            new BooleanSetting(GIF_LOGO, true),
            new BooleanSetting(USERNAME, false),
            new BooleanSetting(UID, true),
            new BooleanSetting(FPS, false),
            new BooleanSetting(PING, true),
            new BooleanSetting(TPS, false),
            new BooleanSetting(COORDS, false),
            new BooleanSetting(BPS, true),
            new BooleanSetting(RAM, true),
            new BooleanSetting(GPU, false));
    private final SimpleHudSettingsPopup settingsPopup = new SimpleHudSettingsPopup();
    private float boundsW = 125f;
    private float boundsH = PILL_H;
    /** Offset from the logical top-row anchor to the visual bounds used by drag. */
    private float boundsOffsetX;

    private final List<Stat> logoGroup = new java.util.ArrayList<>(1);
    private final List<Stat> profileGroup = new java.util.ArrayList<>(3);
    private final List<Stat> connectionGroup = new java.util.ArrayList<>(2);
    private final List<Stat> movementGroup = new java.util.ArrayList<>(2);
    private final List<Stat> hardwareGroup = new java.util.ArrayList<>(2);
    private final List<List<Stat>> topRow = new java.util.ArrayList<>(2);
    private final List<List<Stat>> bottomRow = new java.util.ArrayList<>(3);
    private final List<List<List<Stat>>> rows = new java.util.ArrayList<>(2);
    private final float[] rowWidths = new float[2];
    /** Rows are rebuilt at most once per tick (or immediately when a toggle changes). */
    private long rowsBuiltAt;
    private int rowsMask = Integer.MIN_VALUE;

    private record Stat(String setting, String icon, String label, String value, boolean logo,
                        float labelWidth, float pillWidth) { }

    public SimpleWatermarkElement() {
        super("Watermark", 10f, 10f);
        addSetting(blurSetting);
        addModeSetting(backgroundEffect);
        addMultiBooleanSetting(elements);
        addSliderSetting(scaleSetting);
    }

    @Override
    public boolean usesLiquidGlass() {
        return backgroundEffect.get().equalsIgnoreCase("Жидкое стекло") || realclient.module.impl.misc.ClickGui.isGlassStyle();}

    @Override
    public void render(Renderer2D renderer, FontObject font, int screenWidth, int screenHeight, DrawContext context) {
        populateRows(renderer, MinecraftClient.getInstance());
        if (rows.isEmpty()) {
            boundsW = 125f;
            boundsH = PILL_H;
            boundsOffsetX = 0f;
            return;
        }

        boundsW = 0f;
        for (int i = 0; i < rows.size(); i++) {
            List<List<Stat>> row = rows.get(i);
            float width = rowWidth(renderer, row);
            rowWidths[i] = width;
            boundsW = Math.max(boundsW, width);
        }
        // The GIF is part of the same top line, not an element positioned to
        // the left of it.  Keeping its width in the top-row geometry also makes
        // the lower line centre against the visible Watermark as a whole.
        float topContentWidth = rowWidths[0];
        boolean hasLowerRow = rows.size() > 1;
        float lowerRowWidth = hasLowerRow ? rowWidths[1] : 0f;
        boolean showGifLogo = elements.get(GIF_LOGO);
        float gifWidth = showGifLogo ? LOGO_PILL_SIZE + LOGO_PILL_GAP : 0f;
        float topRowWidth = gifWidth + topContentWidth;
        float lowerOffset = lowerOffset(topRowWidth, lowerRowWidth, hasLowerRow, screenWidth);
        updateHorizontalBounds(topRowWidth, lowerRowWidth, lowerOffset);
        boundsH = rows.size() * PILL_H + Math.max(0, rows.size() - 1) * 16f;
        keepOnScreen(screenWidth);

        // Edge clamping can move the top row into another screen zone.  Recheck
        // the lower-row alignment after the move to avoid stale left/right layout.
        lowerOffset = lowerOffset(topRowWidth, lowerRowWidth, hasLowerRow, screenWidth);
        updateHorizontalBounds(topRowWidth, lowerRowWidth, lowerOffset);
        keepOnScreen(screenWidth);

        if (showGifLogo) drawLogoPill(renderer, x, y);

        float rowY = y;
        for (int rowIndex = 0; rowIndex < rows.size(); rowIndex++) {
            List<List<Stat>> row = rows.get(rowIndex);
            float rowX = rowIndex == 0 ? x + gifWidth : x + lowerOffset;
            for (List<Stat> group : row) {
                float width = groupWidth(renderer, group);
                drawGroup(renderer, group, rowX, rowY, width);
                rowX += width + PILL_GAP;
            }
            rowY += PILL_H + 16f;
        }
    }

    private int elementsMask() {
        int mask = 0;
        for (int i = 0; i < elements.settings.size(); i++) {
            if (elements.settings.get(i).get()) mask |= 1 << i;
        }
        return mask;
    }

    private void populateRows(Renderer2D renderer, MinecraftClient client) {
        int mask = elementsMask();
        long now = System.currentTimeMillis();
        if (mask == rowsMask && now - rowsBuiltAt < 50L) return;
        rowsMask = mask;
        rowsBuiltAt = now;
        logoGroup.clear();
        profileGroup.clear();
        connectionGroup.clear();
        movementGroup.clear();
        hardwareGroup.clear();
        topRow.clear();
        bottomRow.clear();
        rows.clear();

        if (elements.get(LOGO)) logoGroup.add(stat(renderer, LOGO, "A", "RealClient", "v1.0", true));
        if (elements.get(USERNAME)) profileGroup.add(stat(renderer, USERNAME, "e", username(client), "", false));
        if (elements.get(UID)) profileGroup.add(stat(renderer, UID, "o", "UID:", Integer.toString(Math.max(0, Profile.uid)), false));
        if (elements.get(FPS)) profileGroup.add(stat(renderer, FPS, "w", "FPS:", Integer.toString(FastFpsCounter.get(client.getCurrentFps())), false));
        if (elements.get(PING)) connectionGroup.add(stat(renderer, PING, "o", "PING:", ping(client) + "ms", false));
        if (elements.get(TPS)) connectionGroup.add(stat(renderer, TPS, "p", "TPS:", String.format(Locale.ROOT, "%.1f", ServerUtil.TPS), false));
        if (elements.get(COORDS)) movementGroup.add(stat(renderer, COORDS, "x", coordinates(client), "", false));
        if (elements.get(BPS)) movementGroup.add(stat(renderer, BPS, "c", "BPS:", String.format(Locale.ROOT, "%.1f", playerBps(client)), false));
        if (elements.get(RAM)) hardwareGroup.add(stat(renderer, RAM, "d", "RAM:", memoryPercent() + "%", false));
        if (elements.get(GPU)) hardwareGroup.add(stat(renderer, GPU, "p", "GPU:", "--", false));

        if (!logoGroup.isEmpty()) topRow.add(logoGroup);
        if (!profileGroup.isEmpty()) topRow.add(profileGroup);
        if (!topRow.isEmpty()) rows.add(topRow);
        if (!connectionGroup.isEmpty()) bottomRow.add(connectionGroup);
        if (!movementGroup.isEmpty()) bottomRow.add(movementGroup);
        if (!hardwareGroup.isEmpty()) bottomRow.add(hardwareGroup);
        if (!bottomRow.isEmpty()) rows.add(bottomRow);
    }

    private static Stat stat(Renderer2D renderer, String setting, String icon, String label,
                             String value, boolean logo) {
        float labelWidth = renderer.measureText(FontRegistry.SF_MEDIUM, label, TEXT_SIZE, -0.1f).width;
        float valueWidth = renderer.measureText(FontRegistry.SF_MEDIUM, value, TEXT_SIZE, -0.1f).width;
        float width = Math.max(72f, PILL_PAD_X * 2f + (logo ? 0f : ICON_SPACE) + labelWidth
                + (label.isEmpty() ? 0f : 5f) + valueWidth);
        return new Stat(setting, icon, label, value, logo, labelWidth, width);
    }

    private float rowWidth(Renderer2D renderer, List<List<Stat>> groups) {
        float width = 0f;
        for (List<Stat> group : groups) width += groupWidth(renderer, group);
        return width + Math.max(0, groups.size() - 1) * PILL_GAP;
    }

    private float groupWidth(Renderer2D renderer, List<Stat> group) {
        float width = 0f;
        for (Stat stat : group) width += pillWidth(renderer, stat);
        return width;
    }

    private float pillWidth(Renderer2D renderer, Stat stat) {
        return stat.pillWidth();
    }

    private float lowerOffset(float topRowWidth, float lowerRowWidth, boolean hasLowerRow, int screenWidth) {
        if (!hasLowerRow) return 0f;
        float topCenter = x + topRowWidth * .5f;
        if (topCenter < screenWidth / 3f) return 0f;
        if (topCenter > screenWidth * 2f / 3f) return topRowWidth - lowerRowWidth;
        return (topRowWidth - lowerRowWidth) * .5f;
    }

    private void updateHorizontalBounds(float topRowWidth, float lowerRowWidth, float lowerOffset) {
        boundsOffsetX = Math.min(0f, lowerOffset);
        float right = Math.max(topRowWidth, lowerOffset + lowerRowWidth);
        boundsW = Math.max(1f, right - boundsOffsetX);
    }

    private void keepOnScreen(int screenWidth) {
        if (isDragging() || screenWidth <= 0) return;
        float left = x + boundsOffsetX;
        float right = left + boundsW;
        float margin = 6f;
        float correction = left < margin ? margin - left
                : right > screenWidth - margin ? screenWidth - margin - right : 0f;
        if (Math.abs(correction) > .01f) {
            x += correction;
            targetX += correction;
        }
    }

    private void drawGroup(Renderer2D renderer, List<Stat> group, float px, float py, float width) {
        int theme = Renderer2D.ColorUtil.getClientColor();
        boolean header = group.size() == 1 && group.getFirst().logo()
                || group.stream().anyMatch(stat -> stat.setting().equals(USERNAME)
                || stat.setting().equals(UID) || stat.setting().equals(FPS));
        drawSurface(renderer, px, py, width, PILL_H, header);

        float segmentX = px;
        for (int i = 0; i < group.size(); i++) {
            Stat stat = group.get(i);
            float segmentW = pillWidth(renderer, stat);
            drawStat(renderer, stat, segmentX, py, theme);
            segmentX += segmentW;
            if (i < group.size() - 1) {
                renderer.rect(segmentX - .5f, py + 7f, 1f, PILL_H - 14f, .5f, ColorUtil.getColor(255, 8));
            }
        }
    }

    /** Keeps the two Watermark surface types pixel-consistent with SimpleKeybinds. */
    private void drawSurface(Renderer2D renderer, float px, float py, float width, float height, boolean header) {
        float radius = header ? 15f : 13;
        drawSimpleBackground(renderer, backgroundEffect, px, py, width, height, radius,
                blurSetting.get(), 1f, 10f, header ? 65f : 35f, 2f, header ? 35f : 25f);

        if (header) {
            renderer.hudShadow(px, py, width, height, radius, 9f, 0f,
                    ColorUtil.multDark(ColorUtil.theme(85), .15f));
            int headerColor = ColorUtil.multDark(ColorUtil.theme(135), .15f);
            renderer.rect(px, py, width, height, radius, headerColor);
            // The reference header has a denser normal surface.  Keep glass
            // single-pass: its own shader already supplies the extra depth.
            if (!usesLiquidGlass()) renderer.rect(px, py, width, height, radius, ColorUtil.multDark(ColorUtil.theme(75), .15f));
        } else {
            renderer.rect(px, py, width, height, radius,
                    ColorUtil.multDark(ColorUtil.theme(usesLiquidGlass() ? 75 : 85), .15f));
        }
    }

    private void drawLogoPill(Renderer2D renderer, float px, float py) {
        drawSurface(renderer, px, py, LOGO_PILL_SIZE, LOGO_PILL_SIZE, true);
        float inset = 3.5f;
        float imageSize = LOGO_PILL_SIZE - inset * 2f;
        WATERMARK_LOGO.drawCover(renderer, px + inset, py + inset, imageSize, imageSize, imageSize * .5f);
        if (!WATERMARK_LOGO.isReady()) {
            renderer.textCenter(FontRegistry.LOGO, px + LOGO_PILL_SIZE * .5f,
                    py + LOGO_PILL_SIZE * .69f, 49f, "A", Renderer2D.ColorUtil.getClientColor());
        }
    }

    private void drawStat(Renderer2D renderer, Stat stat, float px, float py, int theme) {
        float iconX = px + PILL_PAD_X;
        // The logo pill shows only "RealClient v1.0" (no "V" glyph in front of it).
        if (!stat.logo()) renderer.text(FontRegistry.MON, iconX, py + 29f, 30, stat.icon(), ColorUtil.replAlpha(theme, 255));

        float textX = px + PILL_PAD_X + (stat.logo() ? 0f : ICON_SPACE);
        if (!stat.label().isEmpty()) {
            renderer.text(FontRegistry.SF_MEDIUM, textX, py + 29f, TEXT_SIZE, stat.label(), -1, -0.1f);
            textX += stat.labelWidth() + 5f;
        }
        renderer.text(FontRegistry.SF_MEDIUM, textX, py + 29f, TEXT_SIZE, stat.value(), theme, -0.1f);
    }

    private static String username(MinecraftClient client) {
        return client.getSession() == null ? "Player" : client.getSession().getUsername();
    }

    private static int ping(MinecraftClient client) {
        if (client.player == null || client.getNetworkHandler() == null) return 0;
        var entry = client.getNetworkHandler().getPlayerListEntry(client.player.getUuid());
        return entry == null ? 0 : Math.max(0, entry.getLatency());
    }

    private static String coordinates(MinecraftClient client) {
        if (client.player == null) return "0x 0y 0z";
        return (int) Math.floor(client.player.getX()) + "x "
                + (int) Math.floor(client.player.getY()) + "y "
                + (int) Math.floor(client.player.getZ()) + "z";
    }

    private static double playerBps(MinecraftClient client) {
        return client.player == null ? 0d : client.player.getVelocity().horizontalLength() * 20d;
    }

    private static int memoryPercent() {
        Runtime runtime = Runtime.getRuntime();
        long max = Math.max(1L, runtime.maxMemory());
        return (int) Math.round((runtime.totalMemory() - runtime.freeMemory()) * 100d / max);
    }

    @Override
    public float getEffectiveWidth(Renderer2D renderer, FontObject font) {
        return boundsW;
    }

    @Override
    public float getWidth(Renderer2D renderer, FontObject font) {
        return boundsW;
    }

    @Override
    public float getHeight(Renderer2D renderer, FontObject font) {
        return boundsH;
    }

    @Override
    public float getRenderX(Renderer2D renderer, FontObject font) {
        return x + boundsOffsetX;
    }

    @Override
    public boolean onEditorMousePress(double mouseX, double mouseY, int button,
                                      Renderer2D renderer, FontObject font, int screenWidth, int screenHeight) {
        return settingsPopup.onMousePress(this, mouseX, mouseY, button, renderer, font, screenWidth, screenHeight);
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
