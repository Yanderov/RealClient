package realclient.module.impl.visuals.elements.simple;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ChatScreen;
import realclient.RealClient;
import realclient.hmi.script_wrappers.C;
import realclient.module.api.Module;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.module.api.setting.impl.ModeSetting;
import realclient.module.impl.misc.ClickGui;
import realclient.module.impl.visuals.HudElement;
import realclient.renderengine.render.Renderer2D;
import realclient.utils.render.BorderRadius;
import realclient.utils.render.ColorUtil;
import realclient.utils.render.math.animation.anim.util.Animation2;
import realclient.utils.render.math.animation.anim.util.Easings;
import realclient.utils.render.text.FontObject;
import realclient.utils.render.text.FontRegistry;
import realclient.utils.render.ttf.TtfFonts;

import java.awt.*;
import java.util.HashMap;
import java.util.Map;

@Environment(EnvType.CLIENT)
public class SimpleKeybindsElement extends HudElement {

    private static final float PANEL_PAD   = 6f;
    private static final float COL_GAP     = 6f;
    private static final float HEADER_H    = 35;
    private static final float HEADER_GAP  = 7;
    private static final float ICON_COL_W  = 35;
    private static final float LINE_HEIGHT = 50;
    private static final float COL_PAD_V   = 5f;
    private static final float TEXT_PAD_H  = 12f;

    private static final float MIN_WIDTH   = 190f;
    private static final float TITLE_SIZE  = 33f;
    private static final float NAME_SIZE   = 30.5f;
    private static final float ICON_SIZE   = 30;

    private static final int   PILL_ALPHA  = 12;
    private final ModeSetting backgroundEffect = new ModeSetting("\u0424\u043e\u043d", "\u0420\u0430\u0437\u043c\u044b\u0442\u0438\u0435",
            "\u0420\u0430\u0437\u043c\u044b\u0442\u0438\u0435", "\u0416\u0438\u0434\u043a\u043e\u0435 \u0441\u0442\u0435\u043a\u043b\u043e");
    public static final BooleanSetting BLUR = new BooleanSetting("Размытие", true);
    private final Map<String, Animation2> moduleAnims = new HashMap<>();
    private final Map<String, Animation2> slotAnims   = new HashMap<>();
    private final Animation2 visibilityAnim = new Animation2();
    private final Animation2 elementAnim = new Animation2();
    private final Animation2 widthAnim      = new Animation2();
    private final SimpleHudSettingsPopup settingsPopup = new SimpleHudSettingsPopup();

    private float boundsW = MIN_WIDTH;
    private float boundsH = HEADER_H + PANEL_PAD * 2f;
    /** Layout height from the last render, so getHeight does not walk every module again. */
    private float cachedPanelH = HEADER_H + PANEL_PAD * 2f;
    private static final Map<Integer, String> BIND_LABELS = new HashMap<>();

    public SimpleKeybindsElement() {
        super("Keybinds", 10f, 80f);
        visibilityAnim.set(0.0);
        elementAnim.set(0.0);
        addSetting(BLUR);
        addModeSetting(backgroundEffect);
        addSliderSetting(scaleSetting);
        widthAnim.set(MIN_WIDTH);
    }

    @Override
    public boolean usesLiquidGlass() {
        return backgroundEffect.get().equalsIgnoreCase("Жидкое стекло") || realclient.module.impl.misc.ClickGui.isGlassStyle();}

    @Override
    public void render(Renderer2D r, FontObject font, int screenWidth, int screenHeight, DrawContext ctx) {
        MinecraftClient mc = MinecraftClient.getInstance();
        boolean isChatOpen = mc.currentScreen instanceof ChatScreen;

        float totalSlotHeight = 0;
        float maxNameW = 0f, maxValueW = 0f;
        for (Module mod : RealClient.get.manager.getModules()) {
            if (mod.bind == -1 || mod.hiddenFromBinds) continue;

            Animation2 anim = moduleAnims.computeIfAbsent(mod.name, k -> {
                Animation2 a = new Animation2();
                a.set(0.0);
                return a;
            });
            anim.update();
            anim.run(mod.enable ? 1.0 : 0.0, 0.25, Easings.QUAD_OUT, true);

            Animation2 slot = slotAnims.computeIfAbsent(mod.name, k -> {
                Animation2 a = new Animation2();
                a.set(0.0);
                return a;
            });
            slot.update();
            slot.run(mod.enable ? LINE_HEIGHT : 0.0, 0.25, Easings.QUAD_OUT, true);
            totalSlotHeight += slot.get();

            if (mod.enable) {
                float nameW  = r.measureText(FontRegistry.OUT_MED, mod.name, 33.5f, -0.1f).width;
                String bindLabel = BIND_LABELS.computeIfAbsent(mod.bind, code -> {
                    String label = mod.bindLabel();
                    return label == null ? "" : label;
                });
                float valueW = r.measureText(FontRegistry.OUT_MED, bindLabel, 33.5f).width;
                if (nameW > maxNameW) maxNameW = nameW;
                if (valueW > maxValueW) maxValueW = valueW;
            }
        }

        int enabledCount = 0;
        for (Module mod : RealClient.get.manager.getModules()) {
            if (mod.bind != -1 && mod.enable && !mod.hiddenFromBinds) enabledCount++;
        }
        boolean hasAnyBind = enabledCount > 0;

        boolean shouldShow = isChatOpen || hasAnyBind;
        visibilityAnim.update();
        widthAnim.update();
        elementAnim.update();
        visibilityAnim.run(shouldShow ? 1.0 : 0.0, 0.15, Easings.SINE_OUT, true);
        elementAnim.run(shouldShow ? 1.0 : 0.0, 0.25, Easings.BACK_OUT, true);
        float alpha = (float) visibilityAnim.get();
        float Ealpha = (float) elementAnim.get();

        int theme = Renderer2D.ColorUtil.getClientColor();

        float nameColW  = maxNameW  + TEXT_PAD_H * 2f;
        float valueColW = maxValueW + TEXT_PAD_H * 2f;

        float titleW = r.measureText(FontRegistry.OUT_MED, "Binds", TITLE_SIZE, -0.15f).width;
        float headerPillMin = 14f + titleW + 40f;
        float rightBlockW = Math.max(headerPillMin, nameColW + COL_GAP + valueColW);
        if (rightBlockW > nameColW + COL_GAP + valueColW) {
            nameColW = rightBlockW - COL_GAP - valueColW;
        }

        float panelTarget = totalSlotHeight < 0.5f ? 125f : Math.max(MIN_WIDTH,
                PANEL_PAD * 2f + ICON_COL_W + COL_GAP + nameColW + COL_GAP + valueColW);
        widthAnim.run(panelTarget, 0.2, Easings.CUBIC_OUT);
        float panelW = (float) widthAnim.get();
        boolean alignRowsToRight = x + panelW * 0.5f >= screenWidth * 0.5f;
        float headerX = alignRowsToRight ? x + panelW - 125f : x;

        float x0 = x + PANEL_PAD;
        float iconColX  = x0;
        float valueColX = x + panelW - PANEL_PAD - valueColW;
        float nameColX  = iconColX + ICON_COL_W + COL_GAP;
        float nameColW2 = valueColX - COL_GAP - nameColX;

        float colsH = totalSlotHeight < 0.5f ? 0f : (totalSlotHeight + COL_PAD_V * 2f);
        // Header pill is drawn 44 high at y; row pills are 37 high inside 50-high slots.
        // Bounds follow the drawn content exactly and update even while hidden.
        float panelH = colsH > 0.5f
                ? 44f + HEADER_GAP + COL_PAD_V + (totalSlotHeight - (LINE_HEIGHT - 37f)) + PANEL_PAD
                : 44f + PANEL_PAD;
        this.cachedPanelH = panelH;
        boundsW = panelW;
        boundsH = panelH;
        if (alpha < 0.005f || Ealpha < 0.005f) return;

        float drawY = y - Ealpha * 15f + 15f;
        float headerTop = y;
        drawSimpleBackground(r, backgroundEffect, headerX, y, 125, 44, 15, BLUR.get(), alpha, 10f, 65f, 2f, 35f);
        if(backgroundEffect.is("Размытие") && BLUR.get()) r.blur(headerX, y, 125, 44, 10, 15, alpha);
        r.hudShadow(headerX, y, 125, 44, 15, 9, 0, ColorUtil.multDark(ColorUtil.theme((int) (85 * alpha)), 0.15f));
        r.rect(headerX, y, 125, 44, 15, ColorUtil.multDark(ColorUtil.theme((int) (135 * alpha)), 0.15f));
        r.text(FontRegistry.KIMIKO_2, headerX + 13, y + 31, 31, "c", ColorUtil.theme((int) (255 * alpha)));
        r.text(FontRegistry.OUT_MED, headerX + 36, y + 30, 34, "Keybinds", ColorUtil.replAlpha(-1, alpha));
        if (colsH < 0.5f) {
            boundsW = panelW;
            boundsH = panelH;
            return;
        }

        float colsTop = headerTop + 44f + HEADER_GAP;

        float rowTop = colsTop + COL_PAD_V;
        for (Module mod : RealClient.get.manager.getModules()) {
            if (mod.bind == -1 || mod.hiddenFromBinds) continue;
            Animation2 anim = moduleAnims.get(mod.name);
            Animation2 slot = slotAnims.get(mod.name);
            if (anim == null || slot == null || (anim.get() < 0.01 && slot.get() < 0.5)) continue;

            float rowAlpha = (float) anim.get() * alpha;
            String name  = mod.name;
            String value = mod.bindLabel();
            String glyph = mod.category.getIcon();
            float nameWidth = r.measureText(FontRegistry.OUT_MED, name, 33.5f).width;
            float valueWidth = r.measureText(FontRegistry.OUT_MED, value, 33.5f).width;
            float rowWidth = 104.0f + nameWidth + valueWidth;
            float rowX = (alignRowsToRight ? x + panelW - rowWidth : x) + rowAlpha * 15 - 15;

            float baseY = rowTop + LINE_HEIGHT / 2f + NAME_SIZE * 0.33f - 2;
            if (!usesLiquidGlass()) {
                if(BLUR.get()) r.blur(rowX, rowTop, 37, 37, 10, 11, rowAlpha);
                r.rect(rowX, rowTop, 37, 37, 11, ColorUtil.multDark(ColorUtil.theme((int) (85 * rowAlpha)), 0.15f));
                if(BLUR.get()) r.blur(rowX + 47, rowTop, nameWidth + 20, 37, 10, 11, rowAlpha);
                r.rect(rowX + 47, rowTop, nameWidth + 20, 37, 11, ColorUtil.multDark(ColorUtil.theme((int) (85 * rowAlpha)), 0.15f));
                if(BLUR.get()) r.blur(rowX + 78 + nameWidth, rowTop, valueWidth + 26, 37, 10, 11, rowAlpha);
                r.rect(rowX + 78 + nameWidth, rowTop, valueWidth + 26, 37, 11, ColorUtil.multDark(ColorUtil.theme((int) (85 * rowAlpha)), 0.15f));
            } else {
                r.glass(rowX, rowTop, 37, 37, 11, new Color(255, 255, 255, 10), rowAlpha,
                        35, 2, 1, BLUR.get() ? 0.2f : 0.0f, BLUR.get() ? 25 : 0, true);
                r.rect(rowX, rowTop, 37, 37, 11, ColorUtil.multDark(ColorUtil.theme((int) (75 * rowAlpha)), 0.15f));
                r.glass(rowX + 47, rowTop, nameWidth + 20, 37, 11, new Color(255, 255, 255, 10), rowAlpha,
                        35, 2, 1, BLUR.get() ? 0.2f : 0.0f, BLUR.get() ? 25 : 0, true);
                r.rect(rowX + 47, rowTop, nameWidth + 20, 37, 11, ColorUtil.multDark(ColorUtil.theme((int) (75 * rowAlpha)), 0.15f));
                r.glass(rowX + 78 + nameWidth, rowTop, valueWidth + 26, 37, 11, new Color(255, 255, 255, 10), rowAlpha,
                        35, 2, 1, BLUR.get() ? 0.2f : 0.0f, BLUR.get() ? 25 : 0, true);
                r.rect(rowX + 78 + nameWidth, rowTop, valueWidth + 26, 37, 11, ColorUtil.multDark(ColorUtil.theme((int) (75 * rowAlpha)), 0.15f));

            }
            r.text(FontRegistry.OUT_MED, rowX + 57.5f, baseY - 7.5f, 33.5f, name,
                    ColorUtil.replAlpha(-1, (int) (255 * rowAlpha)), -0.1f);
            r.text(FontRegistry.MON, rowX + 10, baseY - 5, NAME_SIZE + 7, glyph,
                    ColorUtil.replAlpha(theme, (int) (255 * rowAlpha)), -0.1f);
            r.text(FontRegistry.OUT_MED, rowX + 92 + nameWidth
                    , baseY - 7.5f, 33.5f, value,
                    ColorUtil.replAlpha(theme, (int) (255 * rowAlpha)));
            rowTop += (float) slot.get();
        }

        boundsW = panelW;
        boundsH = panelH;
    }

    @Override
    public float getEffectiveWidth(Renderer2D r, FontObject font) {
        return (float) widthAnim.get();
    }

    @Override
    public float getWidth(Renderer2D r, FontObject font) {
        return boundsW;
    }

    @Override
    public float getHeight(Renderer2D r, FontObject font) {
        return this.cachedPanelH;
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
