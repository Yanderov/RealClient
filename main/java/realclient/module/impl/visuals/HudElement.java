package realclient.module.impl.visuals;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.DrawContext;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.module.api.setting.impl.ModeSetting;
import realclient.module.api.setting.impl.MultiBooleanSetting;
import realclient.module.api.setting.impl.SliderSetting;
import realclient.module.impl.misc.ClickGui;
import realclient.renderengine.render.Renderer2D;
import realclient.renderengine.render.pipeline.ShineEffectPipeline;
import realclient.utils.render.BorderRadius;
import realclient.utils.render.ColorUtil;
import realclient.utils.render.math.animation.anim.util.Animation2;
import realclient.utils.render.math.animation.anim.util.Easings;
import realclient.utils.render.text.FontObject;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

@Environment(EnvType.CLIENT)
public abstract class HudElement {

    public String name;
    public float x;
    public float y;
    public int layer;
    public int defaultLayer;

    public final float defaultX;
    public final float defaultY;
    public boolean enabled;
    public final List<BooleanSetting> settings = new ArrayList<>();
    public final List<ModeSetting> modeSettings = new ArrayList<>();
    public final List<MultiBooleanSetting> multiBooleanSettings = new ArrayList<>();
    public final List<SliderSetting> sliderSettings = new ArrayList<>();
    /** Settings shown by the generic Simple HUD editor popup, regardless of concrete setting class. */
    public final List<Object> popupSettings = new ArrayList<>();

    public final List<BooleanSetting> bottomSettings = new ArrayList<>();
    public final List<ModeSetting> bottomModeSettings = new ArrayList<>();
    public final List<MultiBooleanSetting> bottomMultiBooleanSettings = new ArrayList<>();
    public final List<SliderSetting> bottomSliderSettings = new ArrayList<>();
    public boolean settingsOpen = false;

    public final BooleanSetting blurSetting = new BooleanSetting("Размытие", true);
    public static final BooleanSetting outline = new BooleanSetting("Контур", true);
    public SliderSetting scaleSetting = new SliderSetting("Размер", 1.0, 0.5, 2.0, 0.1);

    public static boolean isBlurEnabled() {
        return ClickGui.blur.get();
    }

    /** RealClient HUD shader type (Тип шейдера): Glass/Искажение force the glass surface. */
    public static boolean isHudGlassShader() {
        Hud hud = realclient.RealClient.get == null || realclient.RealClient.get.manager == null
                ? null : realclient.RealClient.get.manager.get(Hud.class);
        return hud != null && (hud.hudShader.is("Glass") || hud.hudShader.is("Искажение"));
    }

    /** RealClient HUD shader type Рект: plain rects, no blur and no glass. */
    public static boolean isHudRectShader() {
        Hud hud = realclient.RealClient.get == null || realclient.RealClient.get.manager == null
                ? null : realclient.RealClient.get.manager.get(Hud.class);
        return hud != null && hud.hudShader.is("Рект");
    }

    /**
     * HUD surfaces follow the HUD shader type (Тип шейдера) only; the ClickGUI
     * "Шейдер" setting governs GUI windows, exactly like ExoWare's separate settings.
     */
    public static boolean isGlobalGlass() {
        return isHudGlassShader();
    }

    public static void drawHudShadow(Renderer2D renderer, float x, float y, float w, float h,
                                     float rounding, float alpha) {
        if (!ClickGui.hudShadow.get() || alpha <= 0.001f || w <= 0.0f || h <= 0.0f) return;

        float opacity = ClickGui.hudShadowOpacity.get().floatValue() * alpha;
        int color = ColorUtil.getColor(0, Math.round(150.0f * opacity));
        renderer.hudShadow(x, y, w, h, rounding,
                ClickGui.hudShadowBlur.get().floatValue(),
                ClickGui.hudShadowSpread.get().floatValue(), color);
    }

    public static void drawHudPanel(Renderer2D renderer, float x, float y, float w, float h, float alpha) {
        int theme = Renderer2D.ColorUtil.getClientColor();
        int panelColor = ColorUtil.multAlpha(ColorUtil.multDark(theme, 0.12f), ClickGui.getHudAlpha() * alpha);
        float rounding = 9f;

        drawHudShadow(renderer, x, y, w, h, rounding, alpha);
        if (!isHudRectShader() && isGlobalGlass()) {
            renderer.glass(x, y, w, h, rounding, new java.awt.Color(255, 255, 255, 10),
                    alpha, ClickGui.silaBlurs.get().floatValue(), 2f, 1.0f, 0.2f, 35f, true);
        } else if (!isHudRectShader() && ClickGui.blur.get()) {
            renderer.blur(x, y, w, h, ClickGui.blurStrengthHud.get().floatValue(), rounding, alpha);
        }
        renderer.rect(x, y, w, h, rounding, panelColor);
        drawHudShine(renderer, x, y, w, h, rounding, alpha);
    }

    public static void drawLegacyHudPanel(
            Renderer2D renderer, float x, float y, float w, float h, float alpha) {
        float rounding = 9f;
        float opacity = ClickGui.getHudAlpha() * alpha;
        int accent = Renderer2D.ColorUtil.getClientColor();
        int top = ColorUtil.multAlpha(ColorUtil.multDark(accent, 0.08f), opacity);
        int bottom = ColorUtil.multAlpha(ColorUtil.multDark(accent, 0.10f), opacity);

        drawHudShadow(renderer, x, y, w, h, rounding, alpha);
        if (ClickGui.blur.get()) {
            renderer.blur(x, y, w, h,
                    ClickGui.blurStrengthHud.get().floatValue(), rounding, alpha);
        }
        renderer.gradient(x, y, w, h, rounding,
                top, top, bottom, bottom, true);

        int line = ColorUtil.multAlpha(
                ColorUtil.multDark(accent, 1.0f), opacity);
        renderer.gradientOutline(x, y, w, h, rounding,
                line, line,
                ColorUtil.replAlpha(line, 0),
                ColorUtil.replAlpha(line, 0),
                1.5f, true);
        drawHudShine(renderer, x, y, w, h, rounding, alpha);
    }

    public static void drawHudShine(Renderer2D renderer, float x, float y,
                                    float w, float h, float rounding, float alpha) {
        if (true) return; // the moving glossy shine on HUD panels is gone for good
        if (!ClickGui.shineHud.get() || alpha <= 0.001f) return;
        ShineEffectPipeline.getInstance().draw(
                renderer, x, y, w, h, rounding, 0.82f * alpha);
    }

    public static void drawSimpleHudShine(Renderer2D renderer, float x, float y,
                                          float w, float h, float alpha) {
        float inset = 1.0f;
        if (w <= inset * 2.0f || h <= inset * 2.0f) return;
        drawHudShine(
                renderer,
                x + inset, y + inset,
                w - inset * 2.0f, h - inset * 2.0f,
                Math.max(0.0f, Math.min(35.0f, h * 0.5f) - inset),
                alpha);
    }

    public static void drawSteppedRect(Renderer2D renderer, float rightX, float topY,
                                       float[] widths, float[] rowHeights, int color,
                                       float corner, float stepRound) {
        if (widths == null || widths.length == 0) return;

        float curY = topY;
        for (int i = 0; i < widths.length; i++) {
            float w = widths[i];
            float h = rowHeights[i];
            if (w < 0.5f || h < 0.5f) { curY += h; continue; }

            float rowX = rightX - w;

            boolean isFirst = (i == 0);
            boolean isLast = (i == widths.length - 1);
            boolean widerThanPrev = !isFirst && widths[i] > widths[i - 1] + 0.5f;
            boolean widerThanNext = !isLast && widths[i] > widths[i + 1] + 0.5f;

            float rTL = isFirst ? corner : (widerThanPrev ? stepRound : 0);
            float rTR = isFirst ? corner : 0;
            float rBL = isLast ? corner : (widerThanNext ? stepRound : 0);
            float rBR = isLast ? corner : 0;

            renderer.rect(rowX, curY, w, h, rTL, rTR, rBR, rBL, color);
            curY += h;
        }
    }

    public final Animation2 alphaAnim = new Animation2();
    public final Animation2 scaleAnim = new Animation2();
    public final Animation2 guideAnim = new Animation2();

    public transient List<HudElement> snapSiblings = java.util.Collections.emptyList();
    public transient boolean dragAltHeld = false;
    public transient boolean dragShiftHeld = false;

    private HudAnchorMath.Alignment horizontalAnchor = HudAnchorMath.Alignment.NONE;
    private float horizontalAnchorFraction = 0.0f;
    private float horizontalAnchorOffset = 0.0f;
    private HudAnchorMath.Alignment verticalAnchor = HudAnchorMath.Alignment.NONE;
    private float verticalAnchorFraction = 0.0f;
    private float verticalAnchorOffset = 0.0f;
    private HudAnchorMath.Alignment automaticHorizontalAlignment = HudAnchorMath.Alignment.NONE;
    private float automaticHorizontalFraction = 0.0f;
    private boolean automaticHorizontalInitialized = false;
    private HudAnchorMath.Alignment automaticVerticalAlignment = HudAnchorMath.Alignment.NONE;
    private float automaticVerticalFraction = 0.0f;
    private boolean automaticVerticalInitialized = false;
    private float automaticObservedWidth = Float.NaN;
    private long automaticWidthStableSinceNanos = 0L;

    public final transient List<GuideLine> guideLines = new ArrayList<>();
    private boolean prevSnapX = false;
    private boolean prevSnapY = false;

    public static final class GuideLine {
        public final boolean vertical;
        public final float pos;
        public final float start;
        public final float end;
        public final boolean element;

        public GuideLine(boolean vertical, float pos, float start, float end, boolean element) {
            this.vertical = vertical;
            this.pos = pos;
            this.start = start;
            this.end = end;
            this.element = element;
        }
    }

    private static final class AxisSnap {
        float newPos;
        float linePos;
        float spanStart;
        float spanEnd;
        float dist;
        boolean screenLine;
        HudAnchorMath.Alignment alignment = HudAnchorMath.Alignment.NONE;
        float screenFraction;
        float screenOffset;
    }

    private boolean dragging = false;
    private float screenDragOffsetX = 0;
    private float screenDragOffsetY = 0;
    private float dragPreviewX = 0;
    private float dragPreviewY = 0;
    private boolean dragPreviewInitialized = false;
    private long dragPreviewLastTime = 0L;

    protected void setDragging(boolean v) {
        this.dragging = v;
    }

    public float targetX;
    public float targetY;
    public boolean targetInitialized = false;
    private long lastMoveTime = 0;

    private final Animation2 hoverAnim = new Animation2();
    private final Map<ModeSetting, Animation2> backgroundStyleTransitions = new IdentityHashMap<>();

    private static final float LERP_SPEED = 18f;
    private static final float DRAG_LERP_SPEED = 24f;
    private static final float EDGE_MARGIN = 8f;
    private static final float GUIDE_EXTENSION = 34f;

    public enum HorizontalLayoutAlignment {
        LEFT,
        CENTER,
        RIGHT
    }

    public HudElement(String name, float defaultX, float defaultY) {
        this.name     = name;
        this.x        = defaultX;
        this.y        = defaultY;
        this.defaultX = defaultX;
        this.defaultY = defaultY;
        this.targetX  = defaultX;
        this.targetY  = defaultY;
        this.enabled  = true;
        hoverAnim.set(0.0);
        alphaAnim.set(1.0);
        scaleAnim.set(1.0);
        guideAnim.set(0.0);
    }

    public float getScale() {
        return (float) scaleAnim.get();
    }

    /** Whether editor overlays should use the same liquid-glass surface as this HUD element. */
    public boolean usesLiquidGlass() {
        return isGlobalGlass();
    }

    private realclient.module.impl.visuals.elements.simple.SimpleHudSettingsPopup editorPopup;

    private realclient.module.impl.visuals.elements.simple.SimpleHudSettingsPopup editorPopup() {
        if (editorPopup == null) {
            editorPopup = new realclient.module.impl.visuals.elements.simple.SimpleHudSettingsPopup();
        }
        return editorPopup;
    }

    /** Smoothly cross-fades an element's blur background and liquid glass. */
    protected final void drawSimpleBackground(Renderer2D renderer, ModeSetting style,
                                              float px, float py, float width, float height, float radius,
                                              boolean blurEnabled, float alpha,
                                              float blurRadius, float glassDistortion,
                                              float glassEdgeLight, float glassInnerDistortion) {
        if (renderer == null || alpha <= 0.001f || width <= 0.0f || height <= 0.0f) return;
        Animation2 transition = backgroundStyleTransitions.computeIfAbsent(style, ignored -> {
            Animation2 created = new Animation2();
            boolean rectStart = isHudRectShader();
            created.set(!rectStart && (isGlobalGlass()
                    || (style != null && style.get().equalsIgnoreCase("\u0416\u0438\u0434\u043a\u043e\u0435 \u0441\u0442\u0435\u043a\u043b\u043e"))) ? 1.0 : 0.0);
            return created;
        });
        transition.update();
        boolean liquid = !isHudRectShader() && (isGlobalGlass()
                || (style != null && style.get().equalsIgnoreCase("\u0416\u0438\u0434\u043a\u043e\u0435 \u0441\u0442\u0435\u043a\u043b\u043e")));
        transition.run(liquid ? 1.0 : 0.0, 0.20, Easings.CUBIC_OUT, true);
        float glassMix = Math.max(0.0f, Math.min(1.0f, (float) transition.get()));
        if (!isHudRectShader() && blurEnabled && glassMix < 0.998f) {
            renderer.blur(px, py, width, height, blurRadius, radius, alpha * (1.0f - glassMix));
        }
        if (glassMix > 0.002f) {
            renderer.glass(px, py, width, height, radius, new java.awt.Color(255, 255, 255, 10),
                    alpha * glassMix, ClickGui.silaBlurs.get().floatValue(), glassEdgeLight, 1.0f,
                    blurEnabled ? .2f : 0.0f, glassInnerDistortion, blurEnabled);
        }
    }

    public void addSetting(BooleanSetting setting) {
        settings.add(setting);
        addPopupSetting(setting);
    }

    public void addModeSetting(ModeSetting setting) {
        modeSettings.add(setting);
        addPopupSetting(setting);
    }

    public void addMultiBooleanSetting(MultiBooleanSetting setting) {
        multiBooleanSettings.add(setting);
        addPopupSetting(setting);
    }

    public void addSliderSetting(SliderSetting setting) {
        sliderSettings.add(setting);
        addPopupSetting(setting);
    }

    /**
     * Shares the scale setting with another HUD variation and keeps every editor registry
     * pointed at the same setting instance.
     */
    public void setScaleSetting(SliderSetting setting) {
        if (setting == null || setting == scaleSetting) return;
        SliderSetting previous = scaleSetting;
        scaleSetting = setting;
        replaceSettingReference(sliderSettings, previous, setting);
        replaceSettingReference(bottomSliderSettings, previous, setting);
        replaceSettingReference(popupSettings, previous, setting);
    }

    private static <T> void replaceSettingReference(List<T> settings, T previous, T replacement) {
        for (int i = 0; i < settings.size(); i++) {
            if (settings.get(i) == previous) settings.set(i, replacement);
        }
    }

    /**
     * Registers any ClickGUI setting class for a Simple HUD popup.  Its visual and input
     * behavior are selected once by {@code SimpleHudPopupSettingRenderer}, not by the element.
     */
    public void addPopupSetting(Object setting) {
        if (setting != null && !popupSettings.contains(setting)) popupSettings.add(setting);
    }

    public BooleanSetting getSetting(String settingName) {
        for (BooleanSetting s : settings) {
            if (s.name.equals(settingName)) return s;
        }
        return null;
    }

    public abstract void render(Renderer2D renderer, FontObject font, int screenWidth, int screenHeight, DrawContext drawContext);
    public abstract float getWidth(Renderer2D renderer, FontObject font);
    public abstract float getHeight(Renderer2D renderer, FontObject font);

    public boolean onEditorMousePress(double mouseX, double mouseY, int button,
                                      Renderer2D renderer, FontObject font,
                                      int screenWidth, int screenHeight) {
        // Default for every element without its own overlay: right-click in the
        // chat editor opens the shared settings popup with all element settings.
        return editorPopup().onMousePress(this, mouseX, mouseY, button,
                renderer, font, screenWidth, screenHeight);
    }

    public void updateEditorOverlay(double mouseX, double mouseY, boolean leftDown,
                                    int screenWidth, int screenHeight) {
        if (editorPopup != null) {
            editorPopup.update(mouseX, mouseY, leftDown, screenWidth, screenHeight, this);
        }
    }

    public void renderEditorOverlay(Renderer2D renderer, FontObject font,
                                    int screenWidth, int screenHeight,
                                    DrawContext drawContext, double mouseX, double mouseY) {
        if (editorPopup != null) {
            editorPopup.render(renderer, this);
        }
    }

    public boolean hasEditorOverlay() {
        return editorPopup != null && editorPopup.hasOverlay();
    }

    public void closeEditorOverlay() {
        if (editorPopup != null) {
            editorPopup.close();
        }
    }

    protected void renderBackground(Renderer2D renderer, float x, float y, float w, float h, float rounding) {
        renderBackground(renderer, x, y, w, h, rounding, 1f);
    }

    protected void renderBackground(Renderer2D renderer, float x, float y, float w, float h, float rounding, float alpha) {
        renderer.rect(x, y, w, h, rounding, ColorUtil.getColor(25,alpha));
        if (isContourEnabled()) {
            renderer.rectOutline(x, y, w, h, rounding, getContourColor(alpha), 1f);
        } else {
            renderer.rectOutline(x, y, w, h, rounding, ColorUtil.getColor(255, (int) (25 * alpha)), 1);
        }
    }

    public static boolean isContourEnabled() {

        return false;
    }

    public static int getContourColor(float alpha) {
        return ColorUtil.replAlpha(Renderer2D.ColorUtil.getClientColor(), (int) (90 * alpha));
    }

    public static int getGlobalContourColor(float alpha) {
        return getContourColor(alpha);
    }

    public static void renderContourRectOutline(Renderer2D renderer, float px, float py, float w, float h, float rounding, float alpha) {
        if (!isContourEnabled()) return;
        renderer.rectOutline(px, py, w, h, rounding, getContourColor(alpha), 1f);
    }

    public static void renderContourSquircleOutline(Renderer2D renderer, float px, float py, float w, float h,
                                                    float squirt, BorderRadius radius, float alpha) {
        if (!isContourEnabled()) return;
        renderer.drawSquircleOutline(px, py, w, h, squirt, radius, getContourColor(alpha), 1f);
    }

    public void updateInteraction(double mouseX, double mouseY, Renderer2D renderer, FontObject font, boolean isPressed) {
        hoverAnim.update();

        boolean hovered = isHovered(mouseX, mouseY, renderer, font);
        hoverAnim.run(hovered ? 1.0 : 0.0, 0.20, Easings.CUBIC_OUT);
    }

    public float getExpand() {
        return 1f;
    }

    public boolean isHovered(double mouseX, double mouseY, Renderer2D renderer, FontObject font) {
        float s = getScale();
        float w = getEffectiveWidth(renderer, font) * s;
        float h = getHeight(renderer, font) * s;
        float visualX = x + scaledRenderOffsetX(renderer, font, s);
        float visualY = y + scaledRenderOffsetY(renderer, font, s);
        return mouseX >= visualX && mouseX <= visualX + w
                && mouseY >= visualY && mouseY <= visualY + h;
    }

    public void onMousePress(double mouseX, double mouseY, Renderer2D renderer, FontObject font) {
        if (isHovered(mouseX, mouseY, renderer, font)) {
            invalidateAutomaticHorizontalAnchor();
            dragging          = true;
            screenDragOffsetX = (float)(mouseX - x);
            screenDragOffsetY = (float)(mouseY - y);
            targetX = x;
            targetY = y;
            targetInitialized = true;
            beginDragPreview(x, y);
        }
    }

    public void onMouseRelease() {
        boolean wasDragging = dragging;
        dragging = false;
        endDragPreview();
        prevSnapX = false;
        prevSnapY = false;

        if (wasDragging && realclient.RealClient.get != null) {
            if (realclient.RealClient.get.configManager != null) realclient.RealClient.get.configManager.autoSave();
            Hud hud = realclient.RealClient.get.manager.get(Hud.class);
            if (hud != null) hud.savePersistentState();
        }
    }

    public void resetPosition() {
        dragging = false;
        endDragPreview();
        clearScreenAnchors();
        targetX = defaultX;
        targetY = defaultY;
        targetInitialized = true;
        prevSnapX = false;
        prevSnapY = false;
        guideLines.clear();
    }

    public void nudge(float dx, float dy, int screenWidth, int screenHeight, Renderer2D renderer, FontObject font) {
        if (!targetInitialized) {
            targetX = x;
            targetY = y;
            targetInitialized = true;
        }
        float s = getScale();
        float w = getEffectiveWidth(renderer, font) * s;
        float h = getHeight(renderer, font) * s;
        float renderOffsetX = scaledRenderOffsetX(renderer, font, s);
        float renderOffsetY = scaledRenderOffsetY(renderer, font, s);
        if (Math.abs(dx) > 0.0001f) clearHorizontalAnchor();
        if (Math.abs(dy) > 0.0001f) clearVerticalAnchor();
        targetX = clampLogicalPosition(targetX + dx, renderOffsetX, w, screenWidth);
        targetY = clampLogicalPosition(targetY + dy, renderOffsetY, h, screenHeight);
    }

    public void onMouseMove(double mouseX, double mouseY, Renderer2D renderer, FontObject font,
                            int screenWidth, int screenHeight) {
        if (!targetInitialized) {
            targetX = x;
            targetY = y;
            targetInitialized = true;
            lastMoveTime = System.currentTimeMillis();
        }

        if (!dragging) {
            applyScreenAnchors(screenWidth, screenHeight, renderer, font);
        }

        long now = System.currentTimeMillis();
        float dt = Math.min((now - lastMoveTime) / 1000f, 0.1f);
        lastMoveTime = now;

        if (dragging) {
            float s = getScale();
            float w = getEffectiveWidth(renderer, font) * s;
            float h = getHeight(renderer, font) * s;
            float renderOffsetX = scaledRenderOffsetX(renderer, font, s);
            float renderOffsetY = scaledRenderOffsetY(renderer, font, s);

            float newX = (float)(mouseX - screenDragOffsetX);
            float newY = (float)(mouseY - screenDragOffsetY);

            boolean freeMove = dragAltHeld;
            guideLines.clear();
            boolean snappedX = false;
            boolean snappedY = false;
            AxisSnap sx = null;
            AxisSnap sy = null;

            if (!freeMove) {
                float base = (float) ClickGui.hudSnapStrength.current;
                float threshold = base * (0.6f + 0.4f * s);

                sx = bestSnapAxis(true, newX, w,
                        newY + renderOffsetY, h, screenWidth, screenHeight,
                        threshold, renderOffsetX, renderer, font);
                if (sx != null) {
                    newX = sx.newPos;
                    guideLines.add(new GuideLine(true, sx.linePos, sx.spanStart, sx.spanEnd, !sx.screenLine));
                    snappedX = true;
                }
                sy = bestSnapAxis(false, newY, h,
                        newX + renderOffsetX, w, screenHeight, screenWidth,
                        threshold, renderOffsetY, renderer, font);
                if (sy != null) {
                    newY = sy.newPos;
                    guideLines.add(new GuideLine(false, sy.linePos, sy.spanStart, sy.spanEnd, !sy.screenLine));
                    snappedY = true;
                }
            }

            updateScreenAnchor(true, sx);
            updateScreenAnchor(false, sy);

            newX = clampLogicalPosition(newX, renderOffsetX, w, screenWidth);
            newY = clampLogicalPosition(newY, renderOffsetY, h, screenHeight);

            prevSnapX = snappedX;
            prevSnapY = snappedY;

            targetX = newX;
            targetY = newY;

            glideDragPreview(targetX, targetY);

            x = dragPreviewX;
            y = dragPreviewY;
        } else {
            float factor = 1f - (float) Math.exp(-LERP_SPEED * dt);
            x += (targetX - x) * factor;
            y += (targetY - y) * factor;
            if (Math.abs(x - targetX) < 0.4f) x = targetX;
            if (Math.abs(y - targetY) < 0.4f) y = targetY;
        }
    }

    private AxisSnap bestSnapAxis(boolean vertical, float pos, float size, float otherPos, float otherSize,
                                  int screenPrimary, int screenSecondary, float threshold,
                                  float renderOffset,
                                  Renderer2D renderer, FontObject font) {
        AxisSnap best = null;
        float localStart = Math.max(0f, otherPos - GUIDE_EXTENSION);
        float localEnd = Math.min(screenSecondary, otherPos + otherSize + GUIDE_EXTENSION);

        if (ClickGui.hudCenterSnap.get()) {

            float[] anchorFractions = { 0.25f, 0.5f, 0.75f };
            for (float anchorFraction : anchorFractions) {
                float anchor = screenPrimary * anchorFraction;

                best = considerScreen(best, pos, anchor - renderOffset, anchor,
                        localStart, localEnd, threshold,
                        HudAnchorMath.Alignment.START, anchorFraction, 0.0f);
                best = considerScreen(best, pos, anchor - size / 2f - renderOffset, anchor,
                        localStart, localEnd, threshold,
                        HudAnchorMath.Alignment.CENTER, anchorFraction, 0.0f);
                best = considerScreen(best, pos, anchor - size - renderOffset, anchor,
                        localStart, localEnd, threshold,
                        HudAnchorMath.Alignment.END, anchorFraction, 0.0f);
            }
        }

        if (ClickGui.hudEdgeSnap.get()) {
            best = considerScreen(best, pos, EDGE_MARGIN - renderOffset, EDGE_MARGIN,
                    localStart, localEnd, threshold,
                    HudAnchorMath.Alignment.START, 0.0f, EDGE_MARGIN);
            best = considerScreen(best, pos, screenPrimary - EDGE_MARGIN - size - renderOffset, screenPrimary - EDGE_MARGIN,
                    localStart, localEnd, threshold,
                    HudAnchorMath.Alignment.END, 1.0f, -EDGE_MARGIN);
        }

        if (ClickGui.hudElementSnap.get()) {
            for (HudElement sib : snapSiblings) {
                if (sib == this) continue;
                float ss = sib.getScale();
                float sibStart;
                float sibSize;
                float sibSecStart;
                float sibSecEnd;
                if (vertical) {
                    sibSize = sib.getEffectiveWidth(renderer, font) * ss;
                    sibStart = sib.x + sib.scaledRenderOffsetX(renderer, font, ss);
                    sibSecStart = sib.y + sib.scaledRenderOffsetY(renderer, font, ss);
                    sibSecEnd = sibSecStart + sib.getHeight(renderer, font) * ss;
                } else {
                    sibSize = sib.getHeight(renderer, font) * ss;
                    sibStart = sib.y + sib.scaledRenderOffsetY(renderer, font, ss);
                    sibSecStart = sib.x + sib.scaledRenderOffsetX(renderer, font, ss);
                    sibSecEnd = sibSecStart + sib.getEffectiveWidth(renderer, font) * ss;
                }
                float sibL = sibStart;
                float sibC = sibStart + sibSize / 2f;
                float sibR = sibStart + sibSize;

                float spanStart = Math.min(otherPos, sibSecStart);
                float spanEnd = Math.max(otherPos + otherSize, sibSecEnd);

                best = consider(best, pos, sibL - renderOffset, sibL, spanStart, spanEnd, false, threshold);
                best = consider(best, pos, sibR - renderOffset, sibR, spanStart, spanEnd, false, threshold);
                best = consider(best, pos, sibL - size - renderOffset, sibL, spanStart, spanEnd, false, threshold);
                best = consider(best, pos, sibR - size - renderOffset, sibR, spanStart, spanEnd, false, threshold);
                best = consider(best, pos, sibC - size / 2f - renderOffset, sibC, spanStart, spanEnd, false, threshold);
            }
        }
        return best;
    }

    private AxisSnap considerScreen(AxisSnap best, float curPos, float candidatePos, float linePos,
                                    float spanStart, float spanEnd, float threshold,
                                    HudAnchorMath.Alignment alignment,
                                    float screenFraction, float screenOffset) {
        AxisSnap result = consider(best, curPos, candidatePos, linePos,
                spanStart, spanEnd, true, threshold);
        if (result != best) {
            result.alignment = alignment;
            result.screenFraction = screenFraction;
            result.screenOffset = screenOffset;
        }
        return result;
    }

    private AxisSnap consider(AxisSnap best, float curPos, float candidatePos, float linePos,
                              float spanStart, float spanEnd, boolean screenLine, float threshold) {
        float dist = Math.abs(candidatePos - curPos);
        if (dist <= threshold && (best == null || dist < best.dist)) {
            AxisSnap a = new AxisSnap();
            a.newPos = candidatePos;
            a.linePos = linePos;
            a.spanStart = spanStart;
            a.spanEnd = spanEnd;
            a.screenLine = screenLine;
            a.dist = dist;
            return a;
        }
        return best;
    }

    public boolean isDragging() {
        return dragging;
    }

    public float getDragPreviewX() {
        return dragPreviewInitialized ? dragPreviewX : x;
    }

    public float getDragPreviewY() {
        return dragPreviewInitialized ? dragPreviewY : y;
    }

    protected void beginDragPreview(float startX, float startY) {
        dragPreviewX = startX;
        dragPreviewY = startY;
        dragPreviewInitialized = true;
        dragPreviewLastTime = System.currentTimeMillis();
    }

    protected void glideDragPreview(float destinationX, float destinationY) {
        if (!dragPreviewInitialized) {
            beginDragPreview(x, y);
        }

        long now = System.currentTimeMillis();
        float dt = Math.min((now - dragPreviewLastTime) / 1000f, 0.1f);
        dragPreviewLastTime = now;
        float factor = 1f - (float) Math.exp(-DRAG_LERP_SPEED * dt);
        dragPreviewX += (destinationX - dragPreviewX) * factor;
        dragPreviewY += (destinationY - dragPreviewY) * factor;
    }

    protected void endDragPreview() {
        dragPreviewInitialized = false;
        dragPreviewLastTime = 0L;
    }

    private void updateScreenAnchor(boolean horizontal, AxisSnap snap) {
        if (snap == null || !snap.screenLine || snap.alignment == HudAnchorMath.Alignment.NONE) {
            if (horizontal) clearHorizontalAnchor();
            else clearVerticalAnchor();
            return;
        }

        if (horizontal) {
            horizontalAnchor = snap.alignment;
            horizontalAnchorFraction = snap.screenFraction;
            horizontalAnchorOffset = snap.screenOffset;
        } else {
            verticalAnchor = snap.alignment;
            verticalAnchorFraction = snap.screenFraction;
            verticalAnchorOffset = snap.screenOffset;
        }
    }

    void applyScreenAnchors(int screenWidth, int screenHeight,
                            Renderer2D renderer, FontObject font) {
        if (dragging) return;
        // positions are plain pixels from the top-left corner: resizing the window never moves or resizes the HUD
        if (true) return;
        float scale = getScale();
        float width = getEffectiveWidth(renderer, font) * scale;
        float renderOffsetX = scaledRenderOffsetX(renderer, font, scale);
        if (horizontalAnchor != HudAnchorMath.Alignment.NONE) {
            float anchoredX = HudAnchorMath.anchoredPosition(screenWidth, width,
                    horizontalAnchorFraction, horizontalAnchorOffset, horizontalAnchor) - renderOffsetX;
            x = anchoredX;
            targetX = anchoredX;
        } else if (screenWidth > 0 && width > 1.0f) {
            if (!automaticHorizontalInitialized && isAutomaticWidthStable(width)) {
                float logicalX = targetInitialized ? targetX : x;
                float visualX = logicalX + renderOffsetX;
                float visualCenter = visualX + width / 2.0f;
                automaticHorizontalAlignment = HudAnchorMath.alignmentForScreenZone(visualCenter, screenWidth);
                float reference = visualX + width * automaticHorizontalAlignment.elementFactor();
                automaticHorizontalFraction = Math.max(0.0f, Math.min(1.0f, reference / screenWidth));
                automaticHorizontalInitialized = true;
            }
            if (automaticHorizontalInitialized) {
                float anchoredX = HudAnchorMath.anchoredPosition(screenWidth, width,
                        automaticHorizontalFraction, 0.0f, automaticHorizontalAlignment) - renderOffsetX;
                x = anchoredX;
                targetX = anchoredX;
            }
        }
        if (verticalAnchor != HudAnchorMath.Alignment.NONE) {
            float height = getHeight(renderer, font) * scale;
            float renderOffset = scaledRenderOffsetY(renderer, font, scale);
            float anchoredY = HudAnchorMath.anchoredPosition(screenHeight, height,
                    verticalAnchorFraction, verticalAnchorOffset, verticalAnchor) - renderOffset;
            y = anchoredY;
            targetY = anchoredY;
        } else if (screenHeight > 0) {
            // no explicit anchor: keep the element at the same relative place when the window size changes (F11)
            float height = getHeight(renderer, font) * scale;
            float renderOffset = scaledRenderOffsetY(renderer, font, scale);
            if (!automaticVerticalInitialized && height > 1.0f) {
                float logicalY = targetInitialized ? targetY : y;
                float visualY = logicalY + renderOffset;
                automaticVerticalAlignment = HudAnchorMath.alignmentForScreenZone(visualY + height / 2.0f, screenHeight);
                float reference = visualY + height * automaticVerticalAlignment.elementFactor();
                automaticVerticalFraction = Math.max(0.0f, Math.min(1.0f, reference / screenHeight));
                automaticVerticalInitialized = true;
            }
            if (automaticVerticalInitialized) {
                float anchoredY = HudAnchorMath.anchoredPosition(screenHeight, height,
                        automaticVerticalFraction, 0.0f, automaticVerticalAlignment) - renderOffset;
                y = anchoredY;
                targetY = anchoredY;
            }
        }
    }

    public void clearScreenAnchors() {
        clearHorizontalAnchor();
        clearVerticalAnchor();
    }

    private void clearHorizontalAnchor() {
        horizontalAnchor = HudAnchorMath.Alignment.NONE;
        horizontalAnchorFraction = 0.0f;
        horizontalAnchorOffset = 0.0f;
        invalidateAutomaticHorizontalAnchor();
    }

    private void clearVerticalAnchor() {
        verticalAnchor = HudAnchorMath.Alignment.NONE;
        verticalAnchorFraction = 0.0f;
        verticalAnchorOffset = 0.0f;
        invalidateAutomaticVerticalAnchor();
    }

    public String getHorizontalAnchorName() {
        if (horizontalAnchor == HudAnchorMath.Alignment.NONE && automaticHorizontalInitialized) {
            return automaticHorizontalAlignment.name();
        }
        return horizontalAnchor.name();
    }

    public float getHorizontalAnchorFraction() {
        if (horizontalAnchor == HudAnchorMath.Alignment.NONE && automaticHorizontalInitialized) {
            return automaticHorizontalFraction;
        }
        return horizontalAnchorFraction;
    }

    public float getHorizontalAnchorOffset() {
        return horizontalAnchor == HudAnchorMath.Alignment.NONE && automaticHorizontalInitialized
                ? 0.0f : horizontalAnchorOffset;
    }

    public String getVerticalAnchorName() {
        if (verticalAnchor == HudAnchorMath.Alignment.NONE && automaticVerticalInitialized) {
            return automaticVerticalAlignment.name();
        }
        return verticalAnchor.name();
    }

    public float getVerticalAnchorFraction() {
        if (verticalAnchor == HudAnchorMath.Alignment.NONE && automaticVerticalInitialized) {
            return automaticVerticalFraction;
        }
        return verticalAnchorFraction;
    }

    public float getVerticalAnchorOffset() {
        return verticalAnchor == HudAnchorMath.Alignment.NONE && automaticVerticalInitialized
                ? 0.0f : verticalAnchorOffset;
    }

    public void restoreScreenAnchors(String horizontalName, float horizontalFraction, float horizontalOffset,
                                     String verticalName, float verticalFraction, float verticalOffset) {
        horizontalAnchor = HudAnchorMath.Alignment.fromConfig(horizontalName);
        horizontalAnchorFraction = horizontalFraction;
        horizontalAnchorOffset = horizontalOffset;
        verticalAnchor = HudAnchorMath.Alignment.fromConfig(verticalName);
        verticalAnchorFraction = verticalFraction;
        verticalAnchorOffset = verticalOffset;
        invalidateAutomaticHorizontalAnchor();
    }

    public void copyPositionStateFrom(HudElement source) {
        x = source.x;
        y = source.y;
        targetX = source.targetX;
        targetY = source.targetY;
        targetInitialized = source.targetInitialized;
        horizontalAnchor = source.horizontalAnchor;
        horizontalAnchorFraction = source.horizontalAnchorFraction;
        horizontalAnchorOffset = source.horizontalAnchorOffset;
        verticalAnchor = source.verticalAnchor;
        verticalAnchorFraction = source.verticalAnchorFraction;
        verticalAnchorOffset = source.verticalAnchorOffset;
        automaticHorizontalAlignment = source.automaticHorizontalAlignment;
        automaticHorizontalFraction = source.automaticHorizontalFraction;
        automaticHorizontalInitialized = source.automaticHorizontalInitialized;
        automaticVerticalAlignment = source.automaticVerticalAlignment;
        automaticVerticalFraction = source.automaticVerticalFraction;
        automaticVerticalInitialized = source.automaticVerticalInitialized;
        automaticObservedWidth = source.automaticObservedWidth;
        automaticWidthStableSinceNanos = source.automaticWidthStableSinceNanos;
    }

    protected HorizontalLayoutAlignment getHorizontalLayoutAlignment(
            int screenWidth, Renderer2D renderer, FontObject font) {
        float scale = getScale();
        float width = getEffectiveWidth(renderer, font) * scale;
        float visualX = x + scaledRenderOffsetX(renderer, font, scale);
        HudAnchorMath.Alignment alignment = HudAnchorMath.alignmentForScreenZone(
                visualX + width / 2.0f, screenWidth);
        return switch (alignment) {
            case END -> HorizontalLayoutAlignment.RIGHT;
            case CENTER -> HorizontalLayoutAlignment.CENTER;
            default -> HorizontalLayoutAlignment.LEFT;
        };
    }

    protected float alignContentX(float containerX, float containerWidth, float contentWidth,
                                  HorizontalLayoutAlignment alignment) {
        float remaining = Math.max(0.0f, containerWidth - contentWidth);
        return switch (alignment) {
            case CENTER -> containerX + remaining / 2.0f;
            case RIGHT -> containerX + remaining;
            case LEFT -> containerX;
        };
    }

    private void invalidateAutomaticVerticalAnchor() {
        automaticVerticalAlignment = HudAnchorMath.Alignment.NONE;
        automaticVerticalFraction = 0.0f;
        automaticVerticalInitialized = false;
    }

    private void invalidateAutomaticHorizontalAnchor() {
        invalidateAutomaticVerticalAnchor();
        automaticHorizontalAlignment = HudAnchorMath.Alignment.NONE;
        automaticHorizontalFraction = 0.0f;
        automaticHorizontalInitialized = false;
        automaticObservedWidth = Float.NaN;
        automaticWidthStableSinceNanos = 0L;
    }

    private boolean isAutomaticWidthStable(float width) {
        long now = System.nanoTime();
        if (!Float.isFinite(automaticObservedWidth)
                || Math.abs(width - automaticObservedWidth) > 0.25f) {
            automaticObservedWidth = width;
            automaticWidthStableSinceNanos = now;
            return false;
        }
        return automaticWidthStableSinceNanos != 0L
                && now - automaticWidthStableSinceNanos >= 120_000_000L;
    }

    private float scaledRenderOffsetX(Renderer2D renderer, FontObject font, float scale) {
        return (getRenderX(renderer, font) - x) * scale;
    }

    private float scaledRenderOffsetY(Renderer2D renderer, FontObject font, float scale) {
        return (getRenderY(renderer, font) - y) * scale;
    }

    private static float clampLogicalPosition(float logicalPosition, float renderOffset,
                                              float visualSize, float screenSize) {
        float min = -renderOffset;
        float max = Math.max(min, screenSize - visualSize - renderOffset);
        return Math.max(min, Math.min(logicalPosition, max));
    }

    public float getEffectiveWidth(Renderer2D renderer, FontObject font) {
        return getWidth(renderer, font);
    }

    public float getRenderX(Renderer2D renderer, FontObject font) {
        return x;
    }

    public float getRenderY(Renderer2D renderer, FontObject font) {
        return y;
    }
}
