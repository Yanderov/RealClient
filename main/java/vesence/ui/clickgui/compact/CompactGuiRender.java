package vesence.ui.clickgui.compact;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.loot.v3.FabricLootPoolBuilder;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.Click;
import ru.fruzz.xtzprotect.sdk.profile.Profile;
import vesence.Vesence;
import vesence.hmi.script_wrappers.C;
import vesence.module.api.Category;
import vesence.module.api.Module;
import vesence.module.api.setting.Setting;
import vesence.module.api.setting.impl.SliderSetting;
import vesence.module.impl.misc.ClickGui;
import vesence.module.impl.visuals.Hud;
import vesence.renderengine.render.Renderer2D;
import vesence.renderengine.render.pipeline.ShineEffectPipeline;
import vesence.renderengine.render.pipeline.ThemeWavePreviewPipeline;
import vesence.ui.clickgui.GuiClient;
import vesence.ui.clickgui.GuiScreen;
import vesence.ui.clickgui.component.render.ClickRippleEffect;
import vesence.ui.clickgui.component.render.ClickGuiSurface;
import vesence.ui.clickgui.component.render.GuiRenderModePopup;
import vesence.ui.clickgui.setup.CompletionSetupPage;
import vesence.ui.clickgui.folet.FoletSwordPreview;
import vesence.ui.clickgui.compact.setting.CompactGuiRenderSetting;
import vesence.utils.render.BorderRadius;
import vesence.utils.render.ColorUtil;
import vesence.utils.render.GifTexture;
import vesence.utils.render.text.ColorFormat;
import vesence.utils.render.text.AnimatedTextField;
import vesence.utils.render.text.FontRegistry;
import vesence.utils.render.math.animation.anim.util.Animation2;
import vesence.utils.render.math.animation.anim.util.Easing;
import vesence.utils.render.math.animation.anim.util.Easings;
import vesence.utils.render.ttf.TtfFonts;

import java.awt.*;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

import static vesence.utils.other.Mathf.clamp01;

@Environment(EnvType.CLIENT)
public class CompactGuiRender {

    private static final int TEXT_COLOR = ColorUtil.getColor(255, 255, 255, 220);
    private static final int SUBTEXT_COLOR = ColorUtil.getColor(180, 180, 180, 180);
    private static final int DIVIDER_COLOR = ColorUtil.getColor(255, 255, 255, 20);
    private static final int SEARCH_BG = ColorUtil.getColor(255, 255, 255, 12);
    private static final int SEARCH_ACTIVE_BG = ColorUtil.getColor(255, 255, 255, 22);
    private static final int LEFT_PANEL_BG = ColorUtil.getColor(15,255);
    private static final int RIGHT_PANEL_BG = ColorUtil.getColor(15,255);
    private static final int CATEGORY_IDLE_BG = ColorUtil.getColor(255, 255, 255, 13);
    private static final int CATEGORY_IDLE_OUTLINE = ColorUtil.getColor(255, 255, 255, 23);
    private static final String VISUALS_DIVINE_ICON = "d";
    private static final String THEME_DIVINE_ICON = "f";
    private static final String SETTINGS_DIVINE_ICON = "h";
    private static final float LEFT_DIVINE_ICON_X = 6.0f;
    private static final float LEFT_DIVINE_ICON_W = 6.0f;
    private static final float LEFT_DIVINE_ICON_H = 6.0f;
    private static final float MODULE_DIVINE_ICON_W = 6.0f;
    private static final float MODULE_DIVINE_ICON_H = 5.0f;
    private static final float SETUP_BUTTON_MARGIN = 11.0f;
    private static final float SETUP_BUTTON_SIZE = 25.0f;
    private static final Animation2 setupButtonHover = new Animation2();
    private static final Object SEARCH_FIELD_ANIMATION = new Object();

    private static final float CPAD = 4;
    private static final float MODULE_CARD_BOTTOM_PADDING = 2f;
    private static final float MODULE_DESCRIPTION_SIDE_PADDING = 2f;
    static final float HUD_SCALE_CARD_H = 34f;
    static final float HUD_SCALE_CARD_GAP = 5f;
    private static final String EMPTY_SETTINGS_GIF_PATH =
            "assets/vesence/textures/gui/2yeopeqamjo91.gif";
    private static final GifTexture EMPTY_SETTINGS_GIF = GifTexture.of(EMPTY_SETTINGS_GIF_PATH, 512);

    private static final int THEME_COLS = 3;
    private static final float THEME_CELL_H = 38f;
    private static final float THEME_CELL_GAP = 6f;
    private static final float THEME_ROW_GAP = 5f;
    private static final float THEME_SWATCH_SIZE = 22f;
    private static final float THEME_CARD_PAD = 6f;
    private static final float THEME_TEXT_GAP = 6f;
    private static final float THEME_CHIP_H = 8.5f;
    private static final float THEME_CARD_RADIUS = 5f;
    private static final float THEME_CHIP_RADIUS = 1.35f;
    private static final int THEME_PALETTE_SLOTS = 3;
    private static final String THEME_CHIP_WIDTH_REFERENCE = "#FFFFFF";
    private static final vesence.module.Theme[] ALL_THEMES =
            vesence.module.Theme.values();
    private static final ThemeWavePreviewPipeline THEME_WAVE_PREVIEW = new ThemeWavePreviewPipeline();
    private static final float EDGE_SHADER_INSET = 1.0f;
    private static final float WINDOW_CONTENT_CLIP_INSET = 2.0f;
    private static final java.util.Map<Module, Object> MODULE_BIND_VALUE_ANIMATION_KEYS = new java.util.HashMap<>();
    private static final java.util.Map<Module, Object> MODULE_BIND_LABEL_ANIMATION_KEYS = new java.util.HashMap<>();
    private static final java.util.Map<Module, Animation2> MODULE_BIND_WIDTH_ANIMS = new java.util.HashMap<>();

    static float getThemeContentX(float panelX) {
        return panelX + CPAD;
    }

    static float getThemeContentY(float panelY) {
        return panelY + CPAD ;
    }

    static float getThemeContentWidth(float panelWidth) {
        return panelWidth - CPAD * 2 - 4;
    }

    static float getThemeContentHeight(float panelHeight) {
        return panelHeight - CPAD * 2 + 4;
    }

    private static int themeRows(int count) {
        return (count + THEME_COLS - 1) / THEME_COLS;
    }

    static float themeGridHeight() {
        int rows = themeRows(ALL_THEMES.length);
        return rows * THEME_CELL_H + Math.max(0, rows - 1) * THEME_ROW_GAP + 2f;
    }

    static float[] themeCellRect(vesence.module.Theme theme, float cX, float cY,
                                 float cW, float scrollOff) {
        int i = 0;
        while (i < ALL_THEMES.length && ALL_THEMES[i] != theme) i++;
        if (i >= ALL_THEMES.length) i = 0;
        float cellW = (cW - THEME_CELL_GAP * (THEME_COLS - 1)) / THEME_COLS;
        int col = i % THEME_COLS;
        int row = i / THEME_COLS;
        float cellX = cX + col * (cellW + THEME_CELL_GAP);
        float cellY = cY + row * (THEME_CELL_H + THEME_ROW_GAP) + scrollOff;
        return new float[]{cellX, cellY, cellW, THEME_CELL_H};
    }

    public static List<Module> getCurrentModules() {

        List<Module> base = CompactGuiScreen.getAllModulesForSearch();
        return base;
    }

    private static final java.util.Map<Module, float[]> CARD_POS = new java.util.HashMap<>();
    private static final java.util.Set<Module> lastSeenModules = new java.util.HashSet<>();

    public static void resetModulePresentationState() {
        CARD_POS.clear();
        lastSeenModules.clear();
    }

    public static final class ModuleCardLayout {
        public final Module module;
        public final float x, y, width, height;
        private ModuleCardLayout(Module module, float x, float y, float width, float height) {
            this.module = module;
            this.x = x;
            this.y = y;
            this.width = width;
            this.height = height;
        }
    }

    public static final class ModuleListLayout {
        public final List<ModuleCardLayout> cards = new ArrayList<>();
        public float totalHeight;
    }

    public static float getDisplayedCardX(Module module, float fallback) {
        float[] position = CARD_POS.get(module);
        return position != null ? position[0] : fallback;
    }

    public static float getDisplayedCardY(Module module, float fallback) {
        float[] position = CARD_POS.get(module);
        return position != null ? position[1] : fallback;
    }

    public static ModuleListLayout buildModuleLayout(Renderer2D renderer, float contentX, float contentY, float contentWidth) {
        ModuleListLayout layout = new ModuleListLayout();
        int columns = contentWidth >= 438.0f ? 3
                : contentWidth >= 292.0f ? 2 : 1;
        float cardW = (contentWidth
                - CompactGuiScreen.MODULE_COL_GAP * (columns - 1)) / columns;
        float[] columnCursors = new float[columns];

        List<Module> modules = CompactGuiScreen.searchText.isEmpty()
                ? CompactGuiScreen.getModulesForCategory(CompactGuiScreen.selectedCategory)
                : getCurrentModules();
        for (int i = 0; i < modules.size(); i++) {
            Module mod = modules.get(i);
            int column = i % columns;
            float h = computeCardHeight(renderer, mod, cardW);
            float cardX = contentX + column
                    * (cardW + CompactGuiScreen.MODULE_COL_GAP);
            layout.cards.add(new ModuleCardLayout(
                    mod, cardX, contentY + columnCursors[column], cardW, h));
            columnCursors[column] += h + CompactGuiScreen.MODULE_ROW_GAP;
        }
        float maxCursor = 0.0f;
        for (float columnCursor : columnCursors) {
            maxCursor = Math.max(maxCursor, columnCursor);
        }
        layout.totalHeight = Math.max(0f,
                maxCursor - CompactGuiScreen.MODULE_ROW_GAP);
        return layout;
    }

    private static float[] getRightPanelBounds(float gx, float gy, float gh) {
        float px = gx + CompactGuiScreen.LEFT_PANEL_W + CompactGuiScreen.LEFT_PANEL_GAP * 2;
        float py = gy + CompactGuiScreen.LEFT_PANEL_GAP;
        float pw = CompactGuiScreen.RIGHT_PANEL_W;
        float ph = gh - CompactGuiScreen.LEFT_PANEL_GAP * 2;
        return new float[]{px, py, pw, ph};
    }

    private static float getContentWidth(float panelW) {
        return panelW - CPAD * 2;
    }

    static float getModuleListWidth(float contentW) {
        return contentW - CompactGuiScreen.MODULE_SETTINGS_GAP
                - getModuleSettingsWidth(contentW);
    }

    static float getModuleSettingsX(float contentX, float contentW) {
        return contentX + getModuleListWidth(contentW) + CompactGuiScreen.MODULE_SETTINGS_GAP;
    }

    static float getModuleSettingsWidth(float contentW) {
        return Math.min(154.0f,
                (contentW - CompactGuiScreen.MODULE_SETTINGS_GAP) * 0.51f);
    }

    static boolean isHudScaleCardVisible() {
        return CompactGuiScreen.selectedCategory == Category.DISPLAY
                && CompactGuiScreen.searchText.isEmpty()
                && !CompactGuiScreen.themeSelected
                && !CompactGuiScreen.clientSelected;
    }

    static SliderSetting getHudScaleSetting() {
        if (Vesence.get == null || Vesence.get.manager == null) return null;
        Hud hud = Vesence.get.manager.get(Hud.class);
        return hud != null ? hud.globalScale : null;
    }

    static float getModuleListY(float contentY) {
        return isHudScaleCardVisible()
                ? contentY + HUD_SCALE_CARD_H + HUD_SCALE_CARD_GAP
                : contentY;
    }

    static float getModuleListHeight(float contentHeight) {
        return isHudScaleCardVisible()
                ? Math.max(1f, contentHeight - HUD_SCALE_CARD_H - HUD_SCALE_CARD_GAP)
                : contentHeight;
    }

    private static void renderHudScaleCard(Renderer2D renderer, float x, float y,
                                           float w, float alpha) {
        SliderSetting scale = getHudScaleSetting();
        if (scale == null) return;

        int accent = Renderer2D.ColorUtil.getClientColor();
        renderer.rect(x, y, w, HUD_SCALE_CARD_H, 6f,
                ColorUtil.replAlpha(-1, (int) (7 * alpha)));
        renderer.rectOutline(x, y, w, HUD_SCALE_CARD_H, 6f,
                ColorUtil.replAlpha(accent, (int) (42 * alpha)), 0.75f);
        renderer.rect(x + 1.5f, y + 6f, 2f, HUD_SCALE_CARD_H - 12f, 1f,
                ColorUtil.replAlpha(accent, (int) (210 * alpha)));

        CompactGuiRenderSetting.renderSetting(
                renderer, scale, x + 5f, y + 5f, w - 10f,
                CompactGuiScreen.currentMouseX, CompactGuiScreen.currentMouseY,
                ColorUtil.replAlpha(Renderer2D.ColorUtil.getOutLineColor(1, 1), 15),
                ColorUtil.replAlpha(Renderer2D.ColorUtil.getMainColor(1, 1), 255),
                ColorUtil.replAlpha(Renderer2D.ColorUtil.getMainColor(1, 1), 12),
                ColorUtil.replAlpha(Renderer2D.ColorUtil.getMainColor(1, 1), 80),
                ColorUtil.replAlpha(Renderer2D.ColorUtil.getTextColor(1, 1), 255),
                alpha
        );
    }

    private static void renderLeftNavEntry(Renderer2D renderer, float x, float y, float width, float height,
                                           String title, String icon, float hoverProgress, float selectProgress,
                                           float alpha, boolean divineIcon) {
        float hoverMix = Math.max(0f, Math.min(1f, hoverProgress));
        int idleBg = ColorUtil.overCol(
                ColorUtil.replAlpha(-1, 0),
                ColorUtil.replAlpha(-1, (int) (9 * alpha)),
                hoverMix);
        int bg = ColorUtil.overCol(
                idleBg,
                ColorUtil.replAlpha(Renderer2D.ColorUtil.getClientColor1(), (int) (20 * alpha)),
                selectProgress
        );

        int idleOutline = ColorUtil.overCol(
                ColorUtil.replAlpha(-1, (int) (6 * alpha)),
                ColorUtil.replAlpha(-1, (int) (16 * alpha)),
                hoverMix);
        int outline = ColorUtil.overCol(
                idleOutline,
                ColorUtil.replAlpha(Renderer2D.ColorUtil.getClientColor1(), (int) (48 * alpha)),
                selectProgress
        );

        int text1 = ColorUtil.overCol(
                ColorUtil.replAlpha(-1, (int) (100 * alpha)),
                ColorUtil.replAlpha(-1, (int) (255 * alpha)),
                selectProgress
        );

        int text2 = ColorUtil.overCol(
                ColorUtil.replAlpha(-1, (int) (100 * alpha)),
                ColorUtil.replAlpha(Renderer2D.ColorUtil.getClientColor(), (int) (255 * alpha)),
                selectProgress
        );

        renderer.rect(x + 6, y + 1, width - 12, height - 2, 4, bg);
        renderer.rectOutline(x + 6, y + 1, width - 12, height - 2, 4, outline, 0.65f);

        float indicatorX = x + 13 + selectProgress * 5 - 5;
        int indicatorColor = ColorUtil.overCol(
                ColorUtil.replAlpha(-1, (int) (0 * alpha)),
                ColorUtil.theme((int) (255 * alpha)), selectProgress);
        int shadowColor = ColorUtil.overCol(
                ColorUtil.replAlpha(-1, (int) (0 * alpha)),
                ColorUtil.theme((int) (45 * alpha)), selectProgress);
        renderer.rect(indicatorX, y + 7.75f, 1, 7, 1, indicatorColor);

        float iconX = x + 12 + selectProgress * 10;
        int iconGlowColor = ColorUtil.overCol(
                ColorUtil.replAlpha(-1, (int) (0 * alpha)),
                ColorUtil.theme((int) (35 * alpha)), selectProgress);
        renderer.text(FontRegistry.MON, iconX, y + height / 2f + 3.75f,
                CompactGuiScreen.LEFT_CATEGORY_ICON_FONT + 2, icon, text2);
        renderer.text(FontRegistry.SU_MEDIUM, x + 22 + selectProgress * 10, y + height / 2f + 3.5f,
                15, title, text1);
    }

    public static float getSettingHeight(Renderer2D renderer, Setting<?> setting, float width) {
        return CompactGuiRenderSetting.getSettingHeight(renderer, setting, width);
    }

    public static void render(Renderer2D renderer, int mouseX, int mouseY, float mainAlpha) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null) return;
        FoletSwordPreview.beginFrame();

        float sw = client.getWindow().getScaledWidth();
        float sh = client.getWindow().getScaledHeight();
        CompactGuiScreen.updateGuiWidth();
        double requestedScale = vesence.module.impl.misc.ClickGui.guiScale.get();
        double fittedScale = CompactGuiScreen.fitScaleToViewport(
                requestedScale, sw, sh);
        CompactGuiScreen.setGuiScaleTarget(fittedScale);
        CompactGuiScreen.x = CompactGuiScreen.resolveGuiX(
                sw / 2f - CompactGuiScreen.GUI_W / 2f);
        CompactGuiScreen.y = CompactGuiScreen.getViewportSafeY(
                sh, CompactGuiScreen.guiScale);
        CompactGuiScreen.currentMouseX = (int) CompactGuiScreen.toGuiX(mouseX, mouseY);
        CompactGuiScreen.currentMouseY = (int) CompactGuiScreen.toGuiY(mouseY);

        CompactGuiScreen.openAnim.update();
        CompactGuiScreen.openAnimY.update();
        CompactGuiScreen.categorySwitchAnim.update();
        CompactGuiScreen.categoryIndicatorY.update();
        CompactGuiScreen.searchAnim.update();
        CompactGuiScreen.mainViewAnim.update();
        CompactGuiScreen.updateModuleListTransition();

        float openVal = (float) CompactGuiScreen.openAnim.getValue();
        float openValY = (float) CompactGuiScreen.openAnimY.getValue();
        if (openVal < 0.01f) return;
        if (openValY < 0.01f) return;

        float alpha = mainAlpha * openVal;

        float gx = CompactGuiScreen.x;
        float gy = CompactGuiScreen.y;
        float gw = CompactGuiScreen.GUI_W;
        float gh = CompactGuiScreen.GUI_H;

        float resizeWarning = CompactGuiScreen.getResizeWarningProgress();
        boolean resizeWarningVisible = resizeWarning > 0.001f;
        if (resizeWarningVisible) {
            renderer.pushTranslation(CompactGuiScreen.getResizeShakeOffset(), 0.0f);
        }

        float userScale = (float) Math.max(0.0001, CompactGuiScreen.guiScale);
        boolean scaled = Math.abs(userScale - 1.0f) > 1.0E-4f;
        if (scaled) {
            renderer.pushScale(userScale, gx + gw / 2f, gy + gh / 2f);
        }
        boolean openingScale = alpha < 0.9995f && !ClickGui.isAppleGuiAnimation();
        if (openingScale) {
            float animationScale = 1.16f - alpha * 0.16f;
            renderer.pushScale(animationScale, gx + gw / 2f, gy + gh / 2f);
        }
        renderer.pushAlpha(alpha);

        float animatedCorner = CompactGuiScreen.getAnimatedCorner(ClickGui.getGuiCorner());
        renderer.drawGuiBackground(gx, gy, gw, gh, animatedCorner, 1.0f);
        float shaderInset = EDGE_SHADER_INSET;
        float shaderCorner = Math.max(0.0f, animatedCorner - shaderInset);
        if (ClickGui.shineGui.get()) {
            ShineEffectPipeline.getInstance().draw(
                    renderer,
                    gx + shaderInset, gy + shaderInset,
                    gw - shaderInset * 2.0f, gh - shaderInset * 2.0f,
                    shaderCorner,
                    0.25f * ClickGuiSurface.getBackgroundAlpha());
        }
        ClickGuiSurface.renderAnimatedOutline(
                renderer, gx, gy, gw, gh, animatedCorner, 1f);
        if (!CompactGuiScreen.remoteRender) {
            renderWidthResizeHandle(
                    renderer, gx, gy, gh, alpha);
        }

        float contentClipCorner = Math.max(
                0.0f, animatedCorner - WINDOW_CONTENT_CLIP_INSET);
        renderer.pushRoundedClipRect(
                gx + WINDOW_CONTENT_CLIP_INSET,
                gy + WINDOW_CONTENT_CLIP_INSET,
                gw - WINDOW_CONTENT_CLIP_INSET * 2.0f,
                gh - WINDOW_CONTENT_CLIP_INSET * 2.0f,
                contentClipCorner, contentClipCorner,
                contentClipCorner, contentClipCorner);
        float normalProgress = 1.0f;
        renderLeftPanel(renderer, gx, gy, gh, 1);
        float tabProgress = Math.max(0.0f, Math.min(1.0f,
                (float) CompactGuiScreen.moduleListAlpha.getValue()));
        float tabOffsetX = (1.0f - tabProgress) * 14.0f
                * (CompactGuiScreen.isModuleFadingOut() ? -1.0f : 1.0f);
        float[] rightBounds = getRightPanelBounds(gx, gy, gh);
        boolean moduleLayoutVisible = !CompactGuiScreen.isSidebarPlaceholderContentSelected()
                && (!CompactGuiScreen.searchText.isEmpty()
                || (!CompactGuiScreen.themeSelected && !CompactGuiScreen.clientSelected));
        if (moduleLayoutVisible) {
            renderer.rect(gx + CompactGuiScreen.GUI_W - 160.5f, CompactGuiScreen.y,
                    0.85f, CompactGuiScreen.GUI_H,
                    ColorUtil.replAlpha(-1, 7));
        }
        renderer.pushClipRect(rightBounds[0], rightBounds[1], rightBounds[2], rightBounds[3]);
        renderRightPanel(renderer, gx, gy, gh, 1, tabOffsetX);
        renderer.popClipRect();
        renderer.popClipRect();
        CompactViewSwitcher.renderViewSwitcher(renderer,
                CompactGuiScreen.currentMouseX, CompactGuiScreen.currentMouseY, 1.0f);        if (resizeWarningVisible) {
            int warningFill = ColorUtil.getColor(255, 24, 32,
                    (int) (72.0f * resizeWarning));
            renderer.rect(gx, gy, gw, gh, animatedCorner, warningFill);
            if (normalProgress > 0.002f) {
                float[] switcherBounds = CompactViewSwitcher.switcherBounds();
                float switcherCorner = Math.min(
                        ClickGui.getGuiCorner(), switcherBounds[3] * 0.5f);
                renderer.rect(
                        switcherBounds[0], switcherBounds[1],
                        switcherBounds[2], switcherBounds[3],
                        switcherCorner,
                        ColorUtil.getColor(255, 24, 32,
                                (int) (72.0f * resizeWarning * normalProgress)));
            }
        }
        if (openingScale) {
            renderer.popScale();
        }
        if (scaled) {
            renderer.popScale();
        }
        renderer.popAlpha();
        if (resizeWarningVisible) {
            renderer.popTransform();
        }
        if (GuiScreen.activeModeSetting != null && GuiScreen.activeModeSetting.opened) {
            renderer.pushAlpha(mainAlpha);
            GuiRenderModePopup.renderModePopup(renderer, mouseX, mouseY, mainAlpha);
            renderer.popAlpha();
        }
        renderSetupButton(renderer, mouseX, mouseY, alpha);
    }

    private static void renderWidthResizeHandle(Renderer2D renderer,
                                                float gx, float gy,
                                                float gh, float alpha) {
        float centerY = gy + gh * 0.5f;
        float[] heights = {11.0f, 8.0f, 6.0f};
        float startX = gx - 10.0f;
        for (int i = 0; i < heights.length; i++) {
            float lineHeight = heights[i];
            renderer.rect(
                    startX + i * 4.0f,
                    centerY - lineHeight * 0.5f,
                    1.25f, lineHeight, 0.62f,
                    ColorUtil.replAlpha(-1, (int) (220.0f * alpha)));
        }
    }

    private static void renderLeftPanel(Renderer2D renderer, float gx, float gy, float gh, float alpha) {
        float px = gx + CompactGuiScreen.LEFT_PANEL_GAP;
        float py = gy + CompactGuiScreen.LEFT_PANEL_GAP + 25;
        float pw = CompactGuiScreen.LEFT_PANEL_W + 5    ;
        float ph = gh - CompactGuiScreen.LEFT_PANEL_GAP * 2;

        CompactGuiScreen.searchAnim.run(CompactGuiScreen.searchActive ? 1.0 : 0.0, 0.2, Easings.CUBIC_OUT);

        float sx = px;
        float sy = py + CompactGuiScreen.LEFT_PADDING;
        float sw = 100;
        float sh = CompactGuiScreen.LEFT_SEARCH_H;

        float searchX = gx  ;
        float searchW = CompactGuiScreen.SEARCH_W;

        int sBg = ColorUtil.overCol(ColorUtil.getColor(255, (int) (10 * alpha)), ColorUtil.replAlpha(-1, (int) (16 * alpha)), CompactGuiScreen.searchAnim.get());
        renderer.rect(searchX + searchW, gy, 0.5f, CompactGuiScreen.GUI_H, 0, ColorUtil.replAlpha(-1, (int) (7 * alpha)));
        renderer.rect(searchX, sy - 3, searchW, sh, 0, sBg);
        float underline = (float) CompactGuiScreen.searchAnim.get();
        if (underline > 0.02f) {
            renderer.rect(searchX, sy - 3 + sh - 1f, searchW * underline, 1f,
                    ColorUtil.replAlpha(Renderer2D.ColorUtil.getClientColor(), (int) (200 * alpha)));
        }
        int sTextCol = ColorUtil.overCol(ColorUtil.getColor(255, (int) (125 * alpha)), ColorUtil.getColor(255, (int) (255 * alpha)), CompactGuiScreen.searchAnim.get());

        renderer.text(FontRegistry.NEWCODE, sx + searchW - 16, sy + sh / 2f + 3.5f - 3,
                14, "l", sTextCol);
        float logoX = px + pw / 2f;
        float logoY = gy + 26 - 4.5f + 3;
        renderer.textCenter(FontRegistry.LOGO, logoX - 6 - (renderer.measureText(FontRegistry.UNBOUNDED, "RealClient", 18).width / 2f), logoY - 4, 18, "A" + ColorFormat.color(255,255,255), new int[] {Renderer2D.ColorUtil.replAlpha(Renderer2D.ColorUtil.getClientColor(), (int) (255 * alpha)),
                Renderer2D.ColorUtil.replAlpha(Renderer2D.ColorUtil.getClientColor(), (int) (200 * alpha))}, 15);
        renderer.textCenter(FontRegistry.UNBOUNDED, logoX + 3, logoY - 5, 18, "RealClient",
                -1);
        AnimatedTextField.render(renderer, SEARCH_FIELD_ANIMATION,
                CompactGuiScreen.searchText, "Поиск",
                CompactGuiScreen.searchActive, CompactGuiScreen.searchSelectAll,
                sx, sy - 3, searchW - 19, sh,
                new AnimatedTextField.Style()
                        .font(FontRegistry.SU_MEDIUM)
                        .fontSize(CompactGuiScreen.SEARCH_FONT + 2.5f)
                        .letterSpacing(0f)
                        .padding(2f, 2f)
                        .baselineOffset(13.5f)
                        .textColor(sTextCol)
                        .placeholderColor(sTextCol)
                        .caretColor(ColorUtil.replAlpha(-1, (int) (255 * alpha)))
                        .selectionColor(ColorUtil.replAlpha(Renderer2D.ColorUtil.getClientColor(), (int) (70 * alpha)))
                        .caret(0.65f, 7f, 1f)
                        .caretGlow(false)
                        .enterAnimation(3f, 180f)
                        .motion(24f, 20f));

        float catStartY = sy + sh + CompactGuiScreen.LEFT_SEARCH_SECTION_GAP;
        float searchDividerY = catStartY - CompactGuiScreen.LEFT_SEARCH_SECTION_GAP * 0.72f;
        renderer.rect(searchX, searchDividerY + 0.75f, searchW, 0.8f,
                ColorUtil.replAlpha(-1, (int) (7 * alpha)));
        for (Category cat : CompactGuiScreen.getMainCategoryOrder()) {
            Animation2 hAnim = CompactGuiScreen.getCategoryHoverAnim(cat);
            Animation2 sAnim = CompactGuiScreen.getCategorySelectAnim(cat);
            float cy = catStartY + CompactGuiScreen.getRenderedCategoryYOffset(cat);
            boolean hov = isHovered(CompactGuiScreen.currentMouseX, CompactGuiScreen.currentMouseY, sx, cy, sw, CompactGuiScreen.LEFT_CATEGORY_H);
            boolean sel = CompactGuiScreen.isCategoryVisuallySelected(cat);

            retargetAnimation(hAnim, hov ? 1.0 : 0.0,
                    0.2, Easings.CUBIC_OUT);
            retargetAnimation(sAnim, sel ? 1.0 : 0.0,
                    0.25, Easings.CUBIC_OUT);

            float hv = (float) hAnim.getValue();
            float sv = (float) sAnim.getValue();
            boolean divineIcon = cat == Category.VISUALS;
            String icon = divineIcon ? VISUALS_DIVINE_ICON : cat.getIcon();
            renderLeftNavEntry(renderer, gx, cy, searchW, CompactGuiScreen.LEFT_CATEGORY_H,
                    cat.getName(), icon, hv, sv, alpha, divineIcon);
        }

        float dividerY = catStartY + CompactGuiScreen.getSidebarSectionYOffset()
                - CompactGuiScreen.LEFT_CATEGORY_SECTION_GAP * 0.72f;
        renderer.rect(gx + 12.5f, dividerY + 3f, searchW - 25f, 0.8f, 0f,
                ColorUtil.replAlpha(-1, (int) (9 * alpha)));
    }

    private static void retargetAnimation(
            Animation2 animation, double target,
            double duration, Easing easing) {
        animation.update();
        if (Math.abs(animation.getToValue() - target) > 1.0E-4) {
            animation.run(target, duration, easing);
        }
    }

    private static void renderSetupButton(Renderer2D renderer, float mouseX, float mouseY, float alpha) {
        float[] bounds = getSetupButtonBounds();
        float x = bounds[0];
        float y = bounds[1];
        boolean hovered = isSetupButtonHovered(mouseX, mouseY);
        setupButtonHover.update();
        setupButtonHover.run(hovered ? 1.0 : 0.0, 0.18, Easings.CUBIC_OUT, true);
        float state = setupButtonHover.get();
        int accent = Renderer2D.ColorUtil.getClientColor();
        renderer.rect(x, y, SETUP_BUTTON_SIZE, SETUP_BUTTON_SIZE, 6.5f,
                ColorUtil.replAlpha(accent, (int) ((10.0f + state * 31.0f) * alpha)));
        renderer.rectOutline(x, y, SETUP_BUTTON_SIZE, SETUP_BUTTON_SIZE, 6.5f,
                ColorUtil.replAlpha(accent, (int) ((20.0f + state * 48.0f) * alpha)), 0.7f);
        TtfFonts.DIVINE.drawGlyphInRect(renderer, SETTINGS_DIVINE_ICON,
                x + 6.8f, y + 6.8f, 11.4f, 11.4f,
                ColorUtil.replAlpha(-1, (int) ((95.0f + state * 160.0f) * alpha)));
    }

    public static boolean isSetupButtonHovered(float mouseX, float mouseY) {
        float[] bounds = getSetupButtonBounds();
        return isHovered(mouseX, mouseY, bounds[0], bounds[1], SETUP_BUTTON_SIZE, SETUP_BUTTON_SIZE);
    }

    private static float[] getSetupButtonBounds() {
        MinecraftClient client = MinecraftClient.getInstance();
        float screenHeight = client != null && client.getWindow() != null
                ? client.getWindow().getScaledHeight() : SETUP_BUTTON_SIZE + SETUP_BUTTON_MARGIN * 2f;
        return new float[]{SETUP_BUTTON_MARGIN, screenHeight - SETUP_BUTTON_MARGIN - SETUP_BUTTON_SIZE};
    }

    private static void renderRightPanel(Renderer2D renderer, float gx, float gy, float gh,
                                         float alpha, float tabOffsetX) {
        float[] b = getRightPanelBounds(gx, gy, gh);
        float px = b[0], py = b[1], pw = b[2], ph = b[3];
        float viewAlpha = alpha;

        if (CompactGuiScreen.themeSelected && CompactGuiScreen.searchText.isEmpty()) {

            renderer.pushTranslation(0.0f, 0.0f);
            renderThemeGrid(renderer, px, py, pw, ph, viewAlpha);
            renderer.popTransform();
            return;
        }

        if (CompactGuiScreen.clientSelected && CompactGuiScreen.searchText.isEmpty()) {
            renderer.pushTranslation(tabOffsetX, 0.0f);
            renderClientSettings(renderer, px, py, pw, ph, viewAlpha);
            renderer.popTransform();
            return;
        }

        float cX = px + CPAD;
        float cY = py + CPAD;
        float cW = getContentWidth(pw);
        float cH = ph - CPAD * 2;
        float listAlpha = Math.max(0.0f, Math.min(1.0f,
                (float) CompactGuiScreen.moduleListAlpha.getValue()));
        float listW = getModuleListWidth(cW);
        float listY = getModuleListY(cY);
        float listH = getModuleListHeight(cH);
        float settingsX = getModuleSettingsX(cX, cW);
        float settingsW = getModuleSettingsWidth(cW);
        ModuleListLayout layout = buildModuleLayout(renderer, cX, listY, listW);
        float totalH = layout.totalHeight;

        CompactGuiScreen.moduleScroll.setSpeed(26);
        CompactGuiScreen.moduleScroll.setMax(totalH, listH);
        boolean hov = isHovered(CompactGuiScreen.currentMouseX, CompactGuiScreen.currentMouseY,
                cX, cY, listW, cH);
        CompactGuiScreen.moduleScroll.setEnabled(hov && totalH > listH);
        CompactGuiScreen.moduleScroll.update();
        float scrollOff = CompactGuiScreen.moduleScroll.getScroll();

        CompactGuiScreen.scrollBarAlpha.update();
        CompactGuiScreen.scrollBarAlpha.run(hov && totalH > listH ? 1.0 : 0.0, 0.25, Easings.CUBIC_OUT);
        float sbAlpha = (float) CompactGuiScreen.scrollBarAlpha.getValue();

        renderer.pushAlpha(listAlpha);
        renderer.pushTranslation(tabOffsetX, 0.0f);
        if (isHudScaleCardVisible()) {
            renderHudScaleCard(renderer, cX, cY, listW, alpha);
        }
        renderer.pushClipRect((int) cX, (int) listY, (int) listW + 1, (int) listH);

        Module newHovered = null;
        java.util.HashSet<Module> nowSeenModules = new java.util.HashSet<>();

        for (int i = 0; i < layout.cards.size(); i++) {
            ModuleCardLayout card = layout.cards.get(i);
            Module mod = card.module;
            float cardH = card.height;

            float targetX = card.x;
            float staggerAlpha = CompactGuiScreen.remoteRender
                    ? 1.0f
                    : CompactGuiScreen.isModuleFadingOut()
                    ? 1.0f
                    : CompactGuiScreen.computeStaggerAlpha(
                            i, CompactGuiScreen.moduleStaggerStart);
            float targetYNo = card.y
                    + (CompactGuiScreen.remoteRender
                            || CompactGuiScreen.isModuleFadingOut()
                            ? 0.0f
                            : CompactGuiScreen.computeStaggerOffset(
                                    i, 12.0f,
                                    CompactGuiScreen.moduleStaggerStart));

            float[] p = CARD_POS.computeIfAbsent(mod, k -> new float[]{targetX, targetYNo});
            nowSeenModules.add(mod);
            if (CompactGuiScreen.remoteRender || !lastSeenModules.contains(mod)) {
                p[0] = targetX;
                p[1] = targetYNo;
            } else {

                p[0] += (targetX - p[0]) * 0.22f;
                p[1] += (targetYNo - p[1]) * 0.22f;
            }
            float cardX = p[0];
            float cardY = p[1] + scrollOff;

            if (cardY + cardH < listY - 5 || cardY > listY + listH + 5) continue;

            renderer.pushAlpha(staggerAlpha);
            Animation2 enableAnim = CompactGuiScreen.getModuleEnableAnim(mod);
            Animation2 hoverAnim = CompactGuiScreen.getModuleHoverAnim(mod);
            if (!CompactGuiScreen.remoteRender) {
                enableAnim.update();
                hoverAnim.update();
                enableAnim.run(mod.enable ? 1.0 : 0.0, 0.2, Easings.SINE_OUT, true);
            }

            boolean isCardHovered = !CompactGuiScreen.remoteRender
                    && isHovered(CompactGuiScreen.currentMouseX, CompactGuiScreen.currentMouseY,
                    cardX, cardY, card.width, cardH);
            if (isCardHovered) newHovered = mod;
            if (!CompactGuiScreen.remoteRender) {
                hoverAnim.run(isCardHovered ? 1.0 : 0.0, 0.15, Easings.CUBIC_OUT);
            }

            float enableVal = CompactGuiScreen.remoteRender
                    ? (mod.enable ? 1.0f : 0.0f)
                    : (float) enableAnim.getValue();

            int bgColor = ColorUtil.overCol(
                    ColorUtil.replAlpha(-1, (int) (2.5f * alpha)),
                    ColorUtil.replAlpha(-1, (int) (5 * alpha)),
                    enableVal);
            int outColor = ColorUtil.overCol(
                    ColorUtil.replAlpha(-1, (int) (6 * alpha)),
                    ColorUtil.replAlpha(-1, (int) (8 * alpha)),
                    enableVal);

            renderer.rect(cardX, cardY, card.width, cardH, 6, bgColor);
            renderer.rectOutline(cardX, cardY, card.width, cardH, 6, outColor, 1);

            renderer.pushRoundedClipRect(cardX + 1, cardY, card.width - 2, cardH - 2, 4, 4, 4, 4);
            renderModuleCard(renderer, mod, cardX, cardY, card.width, cardH, alpha, enableVal);
            renderer.popClipRect();
            renderer.popAlpha();
        }

        renderer.popClipRect();

        lastSeenModules.clear();
        lastSeenModules.addAll(nowSeenModules);

        renderer.popTransform();
        renderer.popAlpha();
        renderModuleSettingsPanel(renderer, settingsX, cY, settingsW, cH, alpha);

        if (newHovered != CompactGuiScreen.hoveredModule) {
            CompactGuiScreen.hoveredModule = newHovered;
            if (newHovered != null) CompactGuiScreen.tooltipDelay = 0f;
        }
    }

    private static void renderModuleSettingsPanel(Renderer2D renderer, float x, float y,
                                                   float w, float h, float alpha) {

        CompactGuiScreen.updateSettingsTransition();
        float settingsProgress = CompactGuiScreen.settingsContentAnim.get();
        float lineProgress = CompactGuiScreen.settingsHeaderLineAnim.get();
        if (lineProgress > 0.002f) {
            float fullLineW = w + 6.5f;
            float lineW = fullLineW * lineProgress;
            float lineX = x - 2.5f + (fullLineW - lineW) * 0.5f;
            renderer.rect(lineX, y + 18, lineW, 0.85f,
                    ColorUtil.replAlpha(-1, (int) (7 * alpha * lineProgress)));
        }

        Module module = CompactGuiScreen.settingsDisplayModule;
        boolean closingToEmpty = module != null
                && CompactGuiScreen.selectedModule == null
                && CompactGuiScreen.isSettingsContentExiting();
        float emptyAlpha = module == null
                ? alpha
                : closingToEmpty ? alpha * (1f - settingsProgress) : 0.0f;
        if (emptyAlpha > 0.002f) {
            renderer.pushAlpha(emptyAlpha);
            renderEmptySettingsPanel(renderer, x, y, w, h);
            renderer.popAlpha();
        }

        float contentAlpha = alpha * settingsProgress;
        if (module == null || contentAlpha <= 0.002f) {
            CompactGuiScreen.settingsScroll.setEnabled(false);
            if (CompactGuiScreen.selectedModule == null && settingsProgress <= 0.01f) {
                CompactGuiScreen.settingsDisplayModule = null;
                CompactGuiScreen.settingsScroll.reset();
            }
            return;
        }

        float direction = CompactGuiScreen.getSettingsSwitchDirection();
        float slide = 10f * (1f - settingsProgress);
        float slideY = CompactGuiScreen.isSettingsContentExiting()
                ? -direction * slide : direction * slide;
        renderer.pushClipRect(x, y, w, h);
        renderer.pushAlpha(contentAlpha);
        renderer.pushTranslation(0.0f, slideY);
        renderModuleSettingsContent(renderer, module, x, y, w, h,
                settingsProgress);
        renderer.popTransform();
        renderer.popAlpha();
        renderer.popClipRect();
        renderer.pushAlpha(contentAlpha);
        renderer.pushTranslation(0.0f, slideY);
        CompactGuiRenderSetting.renderDeferredTooltips(renderer, 1.0f);
        renderer.popTransform();
        renderer.popAlpha();

        if (CompactGuiScreen.selectedModule == null && settingsProgress <= 0.01f) {
            CompactGuiScreen.settingsDisplayModule = null;
            CompactGuiScreen.settingsScroll.reset();
        }
    }

    private static void renderModuleSettingsContent(Renderer2D renderer, Module module,
                                                     float x, float y, float w, float h,
                                                     float settingsProgress) {

        float headerH = CompactGuiScreen.MODULE_SETTINGS_HEADER_H;
        float pad = 5f;
        int accent = Renderer2D.ColorUtil.getClientColor1();
        renderer.pushClipRect(x + pad, y, w - pad * 2, headerH);
        renderer.text(FontRegistry.MON, x + pad + 2, y + 10.5f, 16.5f, module.category.getIcon(),
                ColorUtil.replAlpha(accent, 255));
        renderer.text(FontRegistry.UNBOUNDED, x + pad + 14, y + 10, 15.5f, module.name,
                ColorUtil.replAlpha(-1, 255));
        renderer.text(FontRegistry.SU_MEDIUM, x + pad + 14 + renderer.measureText(FontRegistry.UNBOUNDED, module.name, 15.5f).width + 4, y + 10, 14, "OPTIONS",
                ColorUtil.replAlpha(-1, 55));
        renderer.popClipRect();

        float contentX = x + pad;
        float contentY = y + headerH;
        float contentW = w - pad * 2;
        float contentH = h - headerH - pad;
        java.util.List<Setting<?>> visibleSettings = module.getSettingsForGUI();
        if (visibleSettings.isEmpty()) {
            CompactGuiScreen.settingsScroll.setEnabled(false);
            CompactGuiScreen.settingsScroll.reset();
            renderEmptySettingsPanel(renderer, contentX, contentY, contentW, contentH,
                    "У модуля нет настроек", "Откройте новый модуль");
            return;
        }
        float totalH = 0f;
        for (int i = 0; i < visibleSettings.size(); i++) {
            Setting<?> setting = visibleSettings.get(i);
            totalH += CompactGuiRenderSetting.getSettingHeight(renderer, setting, contentW)
                    + setting.getLayoutGap(CompactGuiRenderSetting.SETTING_GAP);
        }

        boolean hovered = isHovered(CompactGuiScreen.currentMouseX, CompactGuiScreen.currentMouseY,
                x, contentY, w, contentH);
        CompactGuiScreen.settingsScroll.setSpeed(24f);
        CompactGuiScreen.settingsScroll.setMax(totalH + 5f, contentH);
        CompactGuiScreen.settingsScroll.setEnabled(hovered && settingsProgress > 0.85f && totalH > contentH);
        CompactGuiScreen.settingsScroll.update();
        float scroll = CompactGuiScreen.settingsScroll.getScroll();

        CompactGuiRenderSetting.beginDeferredTooltips();
        renderer.pushClipRect(contentX - 1f, contentY, contentW + 2f, contentH);
        float settingY = contentY + scroll;
        for (int i = 0; i < visibleSettings.size(); i++) {
            Setting<?> setting = visibleSettings.get(i);
            float settingH = CompactGuiRenderSetting.getSettingHeight(renderer, setting, contentW);
            if (settingY + settingH >= contentY - 4f && settingY <= contentY + contentH + 4f) {
                CompactGuiRenderSetting.renderSetting(
                        renderer, setting, contentX, settingY, contentW,
                        CompactGuiScreen.currentMouseX, CompactGuiScreen.currentMouseY,
                        ColorUtil.replAlpha(Renderer2D.ColorUtil.getOutLineColor(1, 1), 15),
                        ColorUtil.replAlpha(Renderer2D.ColorUtil.getMainColor(1, 1), 255),
                        ColorUtil.replAlpha(Renderer2D.ColorUtil.getMainColor(1, 1), 12),
                        ColorUtil.replAlpha(Renderer2D.ColorUtil.getMainColor(1, 1), 80),
                        ColorUtil.replAlpha(Renderer2D.ColorUtil.getTextColor(1, 1), 255),
                        1f
                );
            }
            settingY += settingH
                    + setting.getLayoutGap(CompactGuiRenderSetting.SETTING_GAP);
        }
        renderer.popClipRect();
    }

    private static void renderEmptySettingsPanel(Renderer2D renderer, float x, float y,
                                                 float w, float h) {
        renderEmptySettingsPanel(renderer, x, y, w, h,
                "Ну открой уже что нибудь..", null);
    }

    private static void renderEmptySettingsPanel(Renderer2D renderer, float x, float y,
                                                 float w, float h,
                                                 String title, String subtitle) {
        float centerX = x + w * 0.5f;
        float gifSize = Math.min(100f, w * 0.74f);
        float gifY = y + h * 0.5f - gifSize * (subtitle == null ? 0.72f : 0.82f);
        drawCharacterAmbientGlow(renderer, centerX, gifY, gifSize);
        EMPTY_SETTINGS_GIF.drawHighQuality(renderer,
                centerX - gifSize * 0.5f, gifY, gifSize, gifSize);
        CompletionSetupPage.renderWaveText(renderer, title,
                centerX, gifY + gifSize + 18f, 13.5f,
                ColorUtil.replAlpha(-1, 82), 0);
        if (subtitle != null && !subtitle.isEmpty()) {
            CompletionSetupPage.renderWaveText(renderer, subtitle,
                    centerX, gifY + gifSize + 29, 13.5f,
                    ColorUtil.replAlpha(-1, 82), 0);
        }
    }

    private static void drawCharacterAmbientGlow(
            Renderer2D renderer, float centerX, float gifY, float gifSize) {
        float sourceW = gifSize * 0.34f;
        float sourceH = gifSize * 0.42f;
        float sourceX = centerX - sourceW * 0.5f;
        float sourceY = gifY + gifSize * 0.29f;
        renderer.shadow(
                sourceX, sourceY, sourceW, sourceH,
                sourceW * 0.5f,
                38f, 10f,
                ColorUtil.replAlpha(
                        Renderer2D.ColorUtil.getClientColor(), 24));
    }

    private static final java.util.Map<vesence.module.Theme, Animation2> THEME_SELECT_ANIMS = new java.util.HashMap<>();

    private static Animation2 themeSelectAnim(vesence.module.Theme t, boolean selected) {
        Animation2 a = THEME_SELECT_ANIMS.computeIfAbsent(t, k -> {
            Animation2 an = new Animation2();
            an.setValue(selected ? 1.0 : 0.0);
            return an;
        });
        a.update();
        a.run(selected ? 1.0 : 0.0, 0.28, Easings.CUBIC_OUT, true);
        return a;
    }

    private static void renderClientSettings(Renderer2D renderer, float px, float py, float pw, float ph, float alpha) {

        float cX = px + CPAD;
        float cY = py + CPAD;
        float cW = pw - CPAD * 2 - 4;
        float cH = ph - CPAD * 2;

        java.util.List<vesence.module.api.setting.Setting<?>> settings =
                vesence.ui.clickgui.compact.client.ClientSettings.getSettings();

        float totalH = 0f;
        for (int i = 0; i < settings.size(); i++) {
            vesence.module.api.setting.Setting<?> s = settings.get(i);
            totalH += vesence.ui.clickgui.compact.client.CompactGuiRenderClientSetting
                    .getSettingHeight(renderer, s, cW)
                    + s.getLayoutGap(CompactGuiRenderSetting.SETTING_GAP);
        }

        boolean hov = isHovered(CompactGuiScreen.currentMouseX, CompactGuiScreen.currentMouseY, px, py, pw, ph);
        CompactGuiScreen.clientScroll.setSpeed(26);
        CompactGuiScreen.clientScroll.setMax(totalH, cH);
        CompactGuiScreen.clientScroll.setEnabled(hov && totalH > cH);
        CompactGuiScreen.clientScroll.update();
        float scrollOff = CompactGuiScreen.clientScroll.getScroll();

        float listAlpha = (float) CompactGuiScreen.moduleListAlpha.getValue();
        boolean fadingOut = CompactGuiScreen.isModuleFadingOut();

        renderer.pushClipRect((int) cX - 2, (int) cY - 2, (int) cW + 4, (int) cH + 4);

        float curY = cY + scrollOff;
        int idx = 0;
        for (int i = 0; i < settings.size(); i++) {
            vesence.module.api.setting.Setting<?> setting = settings.get(i);
            float sH = vesence.ui.clickgui.compact.client.CompactGuiRenderClientSetting
                    .getSettingHeight(renderer, setting, cW);

            float rowAlpha;
            float slideY;
            if (CompactGuiScreen.remoteRender || CompactGuiScreen.clientSelected) {

                rowAlpha = alpha * listAlpha;
                slideY = 0.0f;
            } else if (fadingOut) {
                rowAlpha = alpha * listAlpha;
                slideY = (1.0f - listAlpha) * 12f;
            } else {
                float staggerA = CompactGuiScreen.computeStaggerAlpha(idx, CompactGuiScreen.moduleStaggerStart);
                rowAlpha = alpha * listAlpha * staggerA;
                slideY = CompactGuiScreen.computeStaggerOffset(idx, 12, CompactGuiScreen.moduleStaggerStart);
            }

            if (curY + sH >= cY - 5 && curY <= cY + cH + 5) {
                vesence.ui.clickgui.compact.client.CompactGuiRenderClientSetting.renderSetting(
                        renderer, setting,
                        cX + slideY, curY, cW,
                        CompactGuiScreen.currentMouseX, CompactGuiScreen.currentMouseY,
                        rowAlpha
                );
            }

            curY += sH
                    + setting.getLayoutGap(CompactGuiRenderSetting.SETTING_GAP);
            idx++;
        }

        renderer.popClipRect();
    }

    private static void renderThemeGrid(Renderer2D renderer, float px, float py, float pw, float ph, float alpha) {
        float cX = getThemeContentX(px);
        float cY = getThemeContentY(py);
        float cW = getThemeContentWidth(pw);
        float cH = getThemeContentHeight(ph);

        vesence.module.Theme[] themes = ALL_THEMES;
        vesence.module.Theme current = vesence.module.impl.visuals.ThemeModule.getCurrentTheme();

        float totalH = themeGridHeight();

        boolean hov = isHovered(CompactGuiScreen.currentMouseX, CompactGuiScreen.currentMouseY, px, py, pw, ph);
        CompactGuiScreen.moduleScroll.setSpeed(26);
        CompactGuiScreen.moduleScroll.setMax(totalH, cH);
        CompactGuiScreen.moduleScroll.setEnabled(hov && totalH > cH);
        CompactGuiScreen.moduleScroll.update();
        float scrollOff = CompactGuiScreen.moduleScroll.getScroll();

        float listAlpha = (float) CompactGuiScreen.moduleListAlpha.getValue();
        boolean fadingOut = CompactGuiScreen.isModuleFadingOut();

        renderer.pushClipRect((int) cX - 2, (int) cY - 2, (int) cW + 4, (int) cH + 1);

        for (int i = 0; i < themes.length; i++) {
            vesence.module.Theme theme = themes[i];
            float[] r = themeCellRect(theme, cX, cY, cW, scrollOff);
            float cellX = r[0], cellY = r[1], cellW = r[2], cellH = r[3];
            if (cellY + cellH < cY - 5 || cellY > cY + cH + 5) continue;

            boolean selected = theme == current;
            boolean cellHov = isHovered(CompactGuiScreen.currentMouseX, CompactGuiScreen.currentMouseY, cellX, cellY, cellW, cellH);

            float cellAlpha;
            float slideY;
            if (CompactGuiScreen.remoteRender || CompactGuiScreen.themeSelected) {

                cellAlpha = alpha * listAlpha;
                slideY = 0.0f;
            } else if (fadingOut) {
                cellAlpha = alpha * listAlpha;
                slideY = (1.0f - listAlpha) * 12f;
            } else {
                float staggerA = CompactGuiScreen.computeStaggerAlpha(i, CompactGuiScreen.moduleStaggerStart);
                cellAlpha = alpha * listAlpha * staggerA;
                slideY = CompactGuiScreen.computeStaggerOffset(i, 12, CompactGuiScreen.moduleStaggerStart);
            }
            float cx2 = cellX;
            float cy2 = cellY + slideY;

            float hv;
            float sel;
            if (CompactGuiScreen.remoteRender) {
                hv = selected ? 1.0f : 0.0f;
                sel = selected ? 1.0f : 0.0f;
            } else {
                Animation2 hovA = CompactGuiScreen.getThemeCellAnim(theme);
                hovA.update();
                hovA.run(cellHov ? 1.0 : 0.0,
                        cellHov ? 0.16 : 0.24, Easings.CUBIC_OUT, true);
                hv = (float) hovA.getValue();
                sel = (float) themeSelectAnim(theme, selected).getValue();
            }

            float ca = cellAlpha;
            float active = Math.max(hv, sel);
            float cardX = cx2;
            float cardLift = hv * 0.55f;
            float cardY = cy2 - cardLift;
            float cardW = cellW;
            float cardH = cellH;

            int neutralSurface = ColorUtil.replAlpha(
                    ColorUtil.getColor(14, 20, 34), (int) (56 * ca));
            int hoverSurface = ColorUtil.replAlpha(-1,
                    (int) ((10 + 8 * hv) * ca));
            int surfaceTL = ColorUtil.overCol(neutralSurface, hoverSurface, hv);
            int surfaceTR = surfaceTL;
            int surfaceBR = surfaceTL;
            int surfaceBL = ColorUtil.overCol(neutralSurface,
                    ColorUtil.replAlpha(-1, (int) (5 * ca)), hv * 0.35f);

            renderer.gradient(cardX, cardY, cardW, cardH,
                    THEME_CARD_RADIUS, surfaceTL, surfaceTR,
                    surfaceBR, surfaceBL);

            int cardOutline = ColorUtil.replAlpha(-1, (int) ((18 + 8 * hv) * ca));
            renderer.rectOutline(cardX, cardY, cardW, cardH,
                    THEME_CARD_RADIUS, cardOutline, 0.65f + hv * 0.25f);

            float swatchX = cardX + THEME_CARD_PAD;
            float swatchY = cardY + (cardH - THEME_SWATCH_SIZE) * 0.5f;
            renderThemeCirclePreview(renderer, swatchX, swatchY, theme, ca, sel, i);

            int textCol = ColorUtil.overCol(ColorUtil.replAlpha(TEXT_COLOR, (int) (180 * ca)),
                    ColorUtil.replAlpha(-1, (int) (255 * ca)), active);
            float textX = swatchX + THEME_SWATCH_SIZE + THEME_TEXT_GAP;
            float textW = Math.max(1f, cardX + cardW - THEME_CARD_PAD - textX);
            float nameSize = 12.2f;
            float nameWidth = renderer.measureText(FontRegistry.SF_SEMI,
                    theme.getName(), nameSize).width;
            float selectedNameOffset = sel * 8.2f;
            if (nameWidth > textW - selectedNameOffset) {
                nameSize = Math.max(7.2f,
                        nameSize * (textW - selectedNameOffset) / nameWidth);
            }
            int textClipX = (int) Math.floor(textX - 1f);
            int textClipRight = (int) Math.ceil(textX + textW);
            renderer.pushClipRect(textClipX, (int) Math.floor(cardY + 2f),
                    Math.max(1, textClipRight - textClipX),
                    Math.max(1, (int) Math.ceil(cardH - 4f)));
            if (sel > 0.01f) {
                float markerScale = 0.60f + sel * 0.40f;
                float markerX = textX + 2.45f;

                float markerY = cardY + 12.7f;
                renderer.drawCircle(markerX, markerY, 2.45f * markerScale,
                        ColorUtil.replAlpha(theme.getMain().getRGB(),
                                (int) (245 * ca * sel)));
            }
            renderer.text(FontRegistry.SF_SEMI, textX + selectedNameOffset,
                    cardY + 15f,
                    nameSize, theme.getName(), textCol);
            renderThemePaletteChips(renderer, theme, textX,
                    cardY + 21f,
                    textW, ca);
            renderer.popClipRect();
        }
        renderer.popClipRect();

        CompactGuiScreen.scrollBarAlpha.update();
        CompactGuiScreen.scrollBarAlpha.run(hov && totalH > cH ? 1.0 : 0.0, 0.25, Easings.CUBIC_OUT);
    }

    private static void renderThemeCirclePreview(Renderer2D renderer, float x, float y,
                                                 vesence.module.Theme theme, float alpha,
                                                 float selected, int index) {
        int[] palette = themePalette(theme);
        if (selected > 0.01f) {
            float centerX = x + THEME_SWATCH_SIZE * 0.5f;
            float centerY = y + THEME_SWATCH_SIZE * 0.5f;
            float radius = THEME_SWATCH_SIZE * 0.5f;
            int glowColor = palette[0];

            renderer.drawCircle(centerX, centerY, radius + 3.1f,
                    ColorUtil.replAlpha(glowColor, (int) (7 * alpha * selected)));
            renderer.drawCircle(centerX, centerY, radius + 1.8f,
                    ColorUtil.replAlpha(glowColor, (int) (12 * alpha * selected)));
            renderer.drawCircle(centerX, centerY, radius + 0.8f,
                    ColorUtil.replAlpha(glowColor, (int) (17 * alpha * selected)));
        }

        float centerX = x + THEME_SWATCH_SIZE * 0.5f;
        float centerY = y + THEME_SWATCH_SIZE * 0.5f;
        float radius = THEME_SWATCH_SIZE * 0.5f;
        renderer.drawCircle(centerX, centerY, radius + 1.55f,
                ColorUtil.replAlpha(palette[0], (int) (40 * alpha)));
        THEME_WAVE_PREVIEW.drawCircleSurface(renderer, x, y, THEME_SWATCH_SIZE,
                palette, theme.isSingleColor(), alpha, index);
    }

    private static void renderThemePaletteChips(Renderer2D renderer,
                                                vesence.module.Theme theme,
                                                float x, float y, float maxWidth,
                                                float alpha) {
        Color[] colors = theme.getColors();
        if (colors.length == 0 || maxWidth <= 1f) return;

        float fontSize = 6.25f;
        float horizontalPad = 1.7f;
        float gap = 1.4f;
        float availableWidth = Math.max(1f, maxWidth - 0.6f);
        String[] labels = new String[colors.length];
        for (int i = 0; i < colors.length; i++) {
            labels[i] = String.format("#%06X", colors[i].getRGB() & 0xFFFFFF);
        }

        float referenceLabelWidth = renderer.measureText(FontRegistry.TEST,
                THEME_CHIP_WIDTH_REFERENCE, fontSize).width;
        float referenceRowWidth = THEME_PALETTE_SLOTS
                * (referenceLabelWidth + horizontalPad * 2f)
                + (THEME_PALETTE_SLOTS - 1) * gap;
        if (referenceRowWidth > availableWidth) {
            float scale = availableWidth / referenceRowWidth;
            fontSize *= scale;
            horizontalPad *= scale;
            gap *= scale;
        }

        float totalWidth = Math.max(0, colors.length - 1) * gap;
        for (String label : labels) {
            totalWidth += renderer.measureText(FontRegistry.TEST,
                    label, fontSize).width + horizontalPad * 2f;
        }
        if (totalWidth > availableWidth) {
            float correction = availableWidth / totalWidth;
            fontSize *= correction;
            horizontalPad *= correction;
            gap *= correction;
        }

        float chipX = x;
        for (int i = 0; i < colors.length; i++) {
            Color color = colors[i];
            float chipWidth = renderer.measureText(FontRegistry.TEST,
                    labels[i], fontSize).width + horizontalPad * 2f;
            int rgb = color.getRGB();
            renderer.rect(chipX, y, chipWidth, THEME_CHIP_H,
                    THEME_CHIP_RADIUS,
                    ColorUtil.replAlpha(rgb, (int) (242 * alpha)));
            float luminance = color.getRed() * 0.299f
                    + color.getGreen() * 0.587f
                    + color.getBlue() * 0.114f;
            int labelColor = luminance > 160f
                    ? ColorUtil.getColor(13, 15, 20, (int) (238 * alpha))
                    : ColorUtil.replAlpha(-1, (int) (238 * alpha));
            renderer.textCenter(FontRegistry.TEST,
                    chipX + chipWidth * 0.5f, y + 6.4f,
                    fontSize, labels[i], labelColor);
            chipX += chipWidth + gap;
        }
    }

    private static int[] themePalette(vesence.module.Theme theme) {
        Color[] colors = theme.getColors();
        int[] palette = new int[colors.length];
        for (int i = 0; i < colors.length; i++) {
            palette[i] = colors[i].getRGB();
        }
        return palette;
    }

    private static void renderModuleCard(Renderer2D renderer, Module mod, float cardX, float cardY,
                                          float cardW, float cardH, float alpha, float enableVal) {
        float pad = CompactGuiScreen.MODULE_CARD_PADDING;
        float cx = cardX + pad;
        float cy = cardY + pad;
        float descriptionW = getModuleDescriptionWidth(cardW);

        int nameCol = ColorUtil.overCol(
                ColorUtil.replAlpha(-1, (int) (80 * alpha)),
                ColorUtil.replAlpha(-1, (int) (255 * alpha)),
                enableVal);
        int nameCol2 = ColorUtil.overCol(
                ColorUtil.replAlpha(TEXT_COLOR, (int) (125 * alpha)),
                ColorUtil.replAlpha(Renderer2D.ColorUtil.getClientColor2(), (int) (255 * alpha)),
                enableVal);
        int iconCol = ColorUtil.overCol(
                ColorUtil.replAlpha(TEXT_COLOR, (int) (0 * alpha)),
                ColorUtil.replAlpha(Renderer2D.ColorUtil.getClientColor(), (int) (255 * alpha)),
                enableVal);

        float togW = 16;
        float togH = 8;
        float togX = cardX + cardW - pad - 4f - togW;
        float togY = cardY + pad + 1.5f;
        int togTrackBg = ColorUtil.overCol(
                ColorUtil.replAlpha(-1, (int)(24 * alpha)),
                ColorUtil.replAlpha(Renderer2D.ColorUtil.getClientColor(), (int)(100 * alpha)),
                enableVal);
        int togTrackBg2 = ColorUtil.overCol(
                ColorUtil.replAlpha(-1, (int)(24 * alpha)),
                ColorUtil.replAlpha(Renderer2D.ColorUtil.getClientColor(), (int)(55 * alpha)),
                enableVal);

        float dotR = togH / 2f - 1.5f;
        float dotX = togX + 2 + enableVal * (togW - togH - 2);
        float dotY = togY + togH / 2f;
        int dotCol = ColorUtil.overCol(ColorUtil.getColor(255, (int) (50 * alpha)), ColorUtil.getColor(255, alpha), enableVal);
        int dotCol2 = ColorUtil.overCol(ColorUtil.getColor(95, alpha), ColorUtil.getColor(195, alpha), enableVal);

        float nameX = cx + 23;
        float nameMaxWidth = Math.max(1f, togX - nameX - 7f);
        float nameFont = 15.25f;
        float nameWidth = renderer.measureText(FontRegistry.OUT_MED, mod.name, nameFont).width;
        if (nameWidth > nameMaxWidth) {
            nameFont = Math.max(9f, nameFont * nameMaxWidth / nameWidth);
        }
        renderer.pushClipRect(nameX, cy, nameMaxWidth, 17f);
        renderer.text(FontRegistry.OUT_MED, nameX, cy + 10,
                nameFont, mod.name, nameCol, 0.1f);
        renderer.popClipRect();
        int moduleIconColor = ColorUtil.overCol(ColorUtil.getColor(255,0), nameCol, enableVal);
        renderer.rect(cx + 2, cy + 2.5f, 16, 9.5f, 5, ColorUtil.overCol(ColorUtil.reAlphaInt(-1, (int) (8 * alpha)),
                ColorUtil.theme((int) (200 * alpha)), enableVal));
        renderer.rectOutline(cx + 2, cy + 2.5f, 16, 9.5f, 5, ColorUtil.overCol(ColorUtil.replAlpha(-1, (int) (14 * alpha)),
                ColorUtil.theme((int) (14 * alpha)), enableVal), 0.25f);
        renderer.rect(cx + 4 + enableVal * 6, cy + 4.25f, 6,6, 5, ColorUtil.overCol(ColorUtil.replAlpha(-1, (int) (95 * alpha)), ColorUtil.replAlpha(-1, alpha), enableVal));

        if(!mod.getSettings().isEmpty()) renderer.textRight(FontRegistry.NUC,cx + cardW - 12, cy + 11.25f, 18, "j", ColorUtil.overCol(ColorUtil.replAlpha(-1, (int) (45 * alpha)),
                ColorUtil.replAlpha(-1, (int) (255 * alpha)), enableVal));
        cy += 18;

        cy += CompactGuiScreen.MODULE_DIVIDER_GAP;
        renderer.rect(cardX - 2, cy - 2.5f, cardW + 4, 0.5f, ColorUtil.overCol(ColorUtil.replAlpha(-1, (int) (5 * alpha)),
                ColorUtil.replAlpha(-1, (int) (10 * alpha)), enableVal));
        cy += 3;

        float bindY = cy;
        String bindText = mod.binding ? "..." : mod.bindLabel();
        float keyTextWidth = renderer.measureText(FontRegistry.SU_MEDIUM, bindText, 12).width;
        float bindButtonTargetWidth = keyTextWidth + 19.5f;
        Animation2 bindWidthAnim = MODULE_BIND_WIDTH_ANIMS.computeIfAbsent(mod, ignored -> {
            Animation2 animation = new Animation2();
            animation.set(bindButtonTargetWidth);
            return animation;
        });
        bindWidthAnim.update();
        if (Math.abs(bindWidthAnim.getToValue() - bindButtonTargetWidth) > 0.01) {
            bindWidthAnim.run(bindButtonTargetWidth, 0.24, Easings.CUBIC_OUT);
        }
        float bindButtonWidth = Math.max(19.5f, bindWidthAnim.get());
        float bindButtonX = cardX + cardW - bindButtonWidth - 4f;
        Object bindValueAnimationKey = MODULE_BIND_VALUE_ANIMATION_KEYS.computeIfAbsent(mod, ignored -> new Object());
        renderModuleBindValue(renderer, bindText, keyTextWidth, bindButtonX,
                bindButtonWidth, bindY, alpha, enableVal, bindValueAnimationKey);

        float bindLabelX = cx + 2f;
        float bindLabelWidth = Math.max(1f, bindButtonX - bindLabelX - 3f);
        int idleLabelColor = ColorUtil.overCol(
                ColorUtil.replAlpha(-1, (int) (65 * alpha)),
                ColorUtil.replAlpha(-1, (int) (255 * alpha)), enableVal);
        String bindLabel = mod.binding ? "Ожидаю захвата клавиши" : "Привязка к клавише";
        Object bindLabelAnimationKey = MODULE_BIND_LABEL_ANIMATION_KEYS.computeIfAbsent(mod, ignored -> new Object());
        renderer.pushClipRect(bindLabelX - 1f, bindY - 2f, bindLabelWidth + 2f, 14f);
        renderer.animatedString(FontRegistry.SU_MEDIUM, bindLabelAnimationKey,
                bindLabelX, bindY + 8.75f, 14.25f, bindLabel, idleLabelColor,
                bindLabelX - 2f, bindY - 3f, bindLabelWidth + 4f, 19f, 8f);
          renderer.popClipRect();
          cy += 13;

          String desc = getModuleDescription(mod);
          if (!desc.isEmpty()) {
              cy += CompactGuiScreen.MODULE_DIVIDER_GAP;
              renderer.rect(cardX - 2, cy, cardW + 4, 0.5f, ColorUtil.overCol(ColorUtil.replAlpha(-1, (int) (5 * alpha)),
                      ColorUtil.replAlpha(-1, (int) (10 * alpha)), enableVal));
              cy += 3;

              List<String> lines = wrapText(renderer, desc, 13, descriptionW);
              int dCol = ColorUtil.replAlpha(SUBTEXT_COLOR, (int) (120 * alpha));
              for (String line : lines) {
                renderer.text(FontRegistry.SU_MEDIUM, cx + 2, cy + 19.5f - 8.5f,
                        13, line, dCol);
                cy += 13 - 3f;
            }
        }

    }

    private static void renderModuleBindValue(Renderer2D renderer, String bindText,
                                              float keyTextWidth, float buttonX, float buttonWidth,
                                              float bindY, float alpha, float enableVal,
                                              Object animationKey) {
        renderer.rect(buttonX, bindY - 0.75f, buttonWidth, 13, 2.5f,
                ColorUtil.replAlpha(-1, (int) (10 * alpha)));
        renderer.rectOutline(buttonX, bindY - 0.75f, buttonWidth, 13, 3.5f,
                ColorUtil.replAlpha(-1, (int) (12 * alpha)), 0.25f);
        int bindValueColor = bindText.contains("NONE")
                ? ColorUtil.replAlpha(-1, (int) (100 * alpha))
                : ColorUtil.overCol(ColorUtil.replAlpha(-1, (int) (155 * alpha)),
                ColorUtil.replAlpha(-1, alpha), enableVal);
        renderer.pushClipRect(buttonX + 11f, bindY - 2f,
                Math.max(1f, buttonWidth - 11f), 16f);
        renderer.animatedString(FontRegistry.SF_SEMI, animationKey,
                buttonX + buttonWidth - 3.5f, bindY + 8.5f, 12, bindText, bindValueColor,
                buttonX + 10f, bindY - 3f, Math.max(1f, buttonWidth - 9f), 18f, 8f, "r");
        renderer.popClipRect();
        renderer.textRight(FontRegistry.RELAKE, buttonX + 13f,
                bindY + 10.5f, 19, "g", bindText.contains("NONE")
                        ? ColorUtil.replAlpha(-1, (int) (100 * alpha))
                        : ColorUtil.overCol(ColorUtil.theme((int) (125 * alpha)),
                        ColorUtil.theme((int) (255 * alpha)), enableVal));
    }

      public static float computeCardHeight(Renderer2D renderer, Module mod, float cardW) {
          float h = CompactGuiScreen.MODULE_CARD_PADDING + MODULE_CARD_BOTTOM_PADDING + 21
                  + CompactGuiScreen.MODULE_DIVIDER_GAP + 3 + 12;

          String desc = getModuleDescription(mod);
          if (!desc.isEmpty()) {
              List<String> lines = wrapText(renderer, desc, 13, getModuleDescriptionWidth(cardW));
              h += CompactGuiScreen.MODULE_DIVIDER_GAP + 3
                      + lines.size() * (15);
          }

          return Math.max(h, CompactGuiScreen.MODULE_CARD_MIN_H) ;
      }

      private static String getModuleDescription(Module mod) {
          if (mod == null || mod.description == null) return "";

          String description = mod.description.trim();
          return "У модуля нет описания".equalsIgnoreCase(description) ? "" : vesence.utils.lang.Lang.tr(description);
      }

    private static float getModuleDescriptionWidth(float cardW) {
        return Math.max(1f, cardW - CompactGuiScreen.MODULE_CARD_PADDING * 2
                - MODULE_DESCRIPTION_SIDE_PADDING * 2);
    }

    public static boolean isHovered(float mouseX, float mouseY, float x, float y, float w, float h) {
        return mouseX >= x && mouseY >= y && mouseX < x + w && mouseY < y + h;
    }

    static List<String> wrapText(Renderer2D renderer, String text, float fontSize, float maxWidth) {
        List<String> result = new ArrayList<>();
        if (text == null || text.isEmpty()) {
            result.add("");
            return result;
        }
        maxWidth = Math.max(1f, maxWidth);
        String[] words = text.trim().split("\\s+");
        StringBuilder current = new StringBuilder();
        for (String word : words) {
            String candidate = current.length() == 0 ? word : current + " " + word;
            if (renderer.measureText(FontRegistry.SU_MEDIUM, candidate, fontSize).width <= maxWidth) {
                if (current.length() > 0) current.append(' ');
                current.append(word);
                continue;
            }

            if (current.length() > 0) {
                result.add(current.toString());
                current.setLength(0);
            }
            if (renderer.measureText(FontRegistry.SU_MEDIUM, word, fontSize).width <= maxWidth) {
                current.append(word);
                continue;
            }

            int offset = 0;
            while (offset < word.length()) {
                int end = word.offsetByCodePoints(offset, 1);
                while (end < word.length()) {
                    int next = word.offsetByCodePoints(end, 1);
                    if (renderer.measureText(FontRegistry.SU_MEDIUM,
                            word.substring(offset, next), fontSize).width > maxWidth) break;
                    end = next;
                }
                String chunk = word.substring(offset, end);
                offset = end;
                if (offset < word.length()) result.add(chunk);
                else current.append(chunk);
            }
        }
        if (current.length() > 0) result.add(current.toString());
        if (result.isEmpty()) result.add("");
        return result;
    }
}
