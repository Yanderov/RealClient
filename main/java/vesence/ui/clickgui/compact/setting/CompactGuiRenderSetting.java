package vesence.ui.clickgui.compact.setting;

import java.awt.*;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.util.Identifier;
import vesence.module.api.setting.Setting;
import vesence.module.api.setting.impl.BindSettings;
import vesence.module.api.setting.impl.ButtonSetting;
import vesence.module.api.setting.impl.BooleanSetting;
import vesence.module.api.setting.impl.HueSetting;
import vesence.module.api.setting.impl.ModeSetting;
import vesence.module.api.setting.impl.MultiBooleanSetting;
import vesence.module.api.setting.impl.NoneSetting;
import vesence.module.api.setting.impl.RangeSliderSetting;
import vesence.module.api.setting.impl.SliderSetting;
import vesence.module.api.setting.impl.StringSetting;
import vesence.utils.lang.Lang;
import vesence.module.api.setting.impl.SubCategorySetting;
import vesence.module.api.setting.impl.TitleSetting;
import vesence.module.api.setting.impl.ThemeSetting;
import vesence.module.Theme;
import vesence.module.impl.visuals.ThemeModule;
import vesence.ui.clickgui.GuiScreen;
import vesence.ui.clickgui.compact.CompactGuiRender;
import vesence.ui.clickgui.compact.CompactGuiScreen;
import vesence.ui.clickgui.component.render.ClickGuiSurface;
import vesence.utils.render.ColorUtil;
import vesence.utils.render.animation.util.Animation;
import vesence.utils.render.math.animation.anim.util.Easings;
import vesence.renderengine.render.Renderer2D;
import vesence.renderengine.render.pipeline.TwoColorRectPipeline;
import vesence.utils.render.math.animation.anim.util.Animation2;
import vesence.utils.render.text.AnimatedText;
import vesence.utils.render.text.AnimatedString;
import vesence.utils.render.text.FontObject;
import vesence.utils.render.text.FontRegistry;
import vesence.utils.render.text.AnimatedTextField;
import vesence.utils.render.utils.KeyUtil;

@Environment(EnvType.CLIENT)
public class CompactGuiRenderSetting {

    private static final TwoColorRectPipeline ANIMATED_GRADIENT_RECT = new TwoColorRectPipeline();
    public static final float SETTING_GAP = 2.0f;

    public static HashMap<String, Animation2> modeAnimations = new HashMap<>();
    public static HashMap<String, Animation2> multiBoolAnimations = new HashMap<>();
    private static final HashMap<BindSettings, Animation2> bindWidthAnimations = new HashMap<>();
    private static final HashMap<BindSettings, Object> bindValueAnimationKeys = new HashMap<>();

    private static final Identifier HUE_TEXTURE =
            Identifier.of("vesence", "textures/gui/hue.png");
    private static final Identifier AUTO_FLY_BUG_TEXTURE =
            Identifier.of("vesence", "textures/gui/warnings/bug.png");
    private static final String AUTO_FLY_SETTING_NAME = "Авто-взлёт";
    private static final Animation2 AUTO_FLY_TOOLTIP_ANIMATION = new Animation2();
    private static boolean autoFlyTooltipSeen;
    private static boolean autoFlyTooltipHovered;
    private static float autoFlyTooltipRowX;
    private static float autoFlyTooltipRowY;
    private static float autoFlyTooltipRowW;
    private static float autoFlyTooltipBugX;
    private static float autoFlyTooltipBugY;
    private static float autoFlyTooltipAlpha = 1.0f;
    public static final float C_HUE_PREVIEW_H = 10f;
    public static final float C_HUE_CONTENT_TOP = 14f;
    public static final float C_HUE_BAR_H = 5f;
    public static final float C_HUE_BAR_GAP = 6f;
    public static final float C_HUE_BOTTOM = 4f;
    public static final int C_HUE_BAR_COUNT = 4;

    private static final HashMap<String, Float> scrollOffsets = new HashMap<>();
    private static final HashMap<String, Long> scrollUpdateTimes = new HashMap<>();
    private static final HashMap<String, Long> scrollVisibleTimes = new HashMap<>();
    private static final float SCROLL_SPEED = 22.0f;
    private static final float SCROLL_GAP = 12.0f;
    private static final long SCROLL_DELAY = 1200L;
    private static final long SCROLL_RESET_AFTER_IDLE = 350L;

    private static final float LF = 14;
    private static final float CF = 12;
    private static final float VF = 12;
    private static final float PAD = 3;
    private static final float CHIP_H = 12;
    private static final float CHIP_PAD = 3;
    private static final float CHIP_GAP = 4;
    private static final float BOOLEAN_TOGGLE_W = 18f;
    private static final float BOOLEAN_TOGGLE_H = 10f;
    private static final float BOOLEAN_DESCRIPTION_FONT = 13.25f;
    private static final float BOOLEAN_DESCRIPTION_LINE_H = 9f;
    private static final float TITLE_HEIGHT = 16f;
    private static final float TITLE_FONT = 18;

    public static float hueExpandedExtra() {
        float total = C_HUE_CONTENT_TOP + C_HUE_BAR_COUNT * C_HUE_BAR_H
                + (C_HUE_BAR_COUNT - 1) * C_HUE_BAR_GAP + C_HUE_BOTTOM;
        return total - C_HUE_PREVIEW_H;
    }

    public static float hueBarY(float renderY, int index) {
        return renderY + C_HUE_CONTENT_TOP
                + index * (C_HUE_BAR_H + C_HUE_BAR_GAP);
    }

    private static String formatOne(double value, double increment, boolean percent) {
        if (percent) {
            return String.format("%.0f%%", value);
        } else if (increment >= 1.0) {
            return String.valueOf((int) Math.round(value));
        } else {
            int d = Math.max(1, (int) Math.ceil(-Math.log10(increment)));
            return String.format("%." + d + "f", value);
        }
    }

    private static String formatRange(RangeSliderSetting s) {
        return formatOne(s.valueFrom, s.increment, s.percent) + " - " + formatOne(s.valueTo, s.increment, s.percent);
    }

    private static float getScrollOffset(String key, float textWidth, float areaWidth, long now) {
        float maxScroll = Math.max(0f, textWidth - areaWidth);
        if (maxScroll <= 0f) return 0f;
        if (!scrollVisibleTimes.containsKey(key)) scrollVisibleTimes.put(key, now);
        if (!scrollUpdateTimes.containsKey(key)) scrollUpdateTimes.put(key, now);
        if (!scrollOffsets.containsKey(key)) scrollOffsets.put(key, 0f);
        long visibleTime = scrollVisibleTimes.get(key);
        long lastUpdate = scrollUpdateTimes.get(key);
        if (now - lastUpdate > SCROLL_RESET_AFTER_IDLE) {
            visibleTime = now;
            lastUpdate = now;
            scrollVisibleTimes.put(key, now);
            scrollUpdateTimes.put(key, now);
            scrollOffsets.put(key, 0f);
        }
        float offset = scrollOffsets.get(key);
        float delta = (now - lastUpdate) / 750.0f;
        scrollUpdateTimes.put(key, now);
        float cycleWidth = textWidth + SCROLL_GAP;
        if (now - visibleTime >= SCROLL_DELAY) {
            offset += delta * SCROLL_SPEED;
            if (offset >= cycleWidth) offset -= cycleWidth;
        }
        scrollOffsets.put(key, offset);
        return offset;
    }

    public static void clearScrollState() {
        scrollOffsets.clear();
        scrollUpdateTimes.clear();
        scrollVisibleTimes.clear();
    }

    public static void clearScrollState(String key) {
        if (key == null) return;
        scrollOffsets.remove(key);
        scrollUpdateTimes.remove(key);
        scrollVisibleTimes.remove(key);
    }

    public static void renderScrollingText(Renderer2D r, String key, String text, float textX, float textY, float fontSize, int color, float areaX, float areaWidth, float areaHeight) {
        float textWidth = r.measureText(FontRegistry.SF_MEDIUM, text, fontSize).width;
        float maxScroll = Math.max(0f, textWidth - areaWidth);
        long now = System.currentTimeMillis();
        int clipX = (int) Math.floor(areaX);
        int clipY = (int) Math.floor(textY - fontSize + 2f);
        int clipW = Math.max(1, (int) Math.ceil(areaX + areaWidth) - clipX);
        int clipH = Math.max(1, (int) Math.ceil(textY - fontSize + 2f + areaHeight) - clipY);
        r.pushClipRect(clipX, clipY, clipW, clipH);
        if (maxScroll > 1f) {
            float offset = getScrollOffset(key, textWidth, areaWidth, now);
            float cycleWidth = textWidth + SCROLL_GAP;
            r.text(FontRegistry.SF_MEDIUM, textX - offset, textY, fontSize, text, color);
            r.text(FontRegistry.SF_MEDIUM, textX - offset + cycleWidth, textY, fontSize, text, color);
        } else {
            scrollOffsets.remove(key);
            scrollUpdateTimes.remove(key);
            scrollVisibleTimes.remove(key);
            r.text(FontRegistry.SF_MEDIUM, textX, textY, fontSize, text, color);
        }
        r.popClipRect();
    }
    public static void renderScrollingText(Renderer2D r, FontObject font, String key, String text, float textX, float textY, float fontSize, int color, float areaX, float areaWidth, float areaHeight) {
        float textWidth = r.measureText(font, text, fontSize).width;
        float maxScroll = Math.max(0f, textWidth - areaWidth);
        long now = System.currentTimeMillis();
        int clipX = (int) Math.floor(areaX);
        int clipY = (int) Math.floor(textY - fontSize + 2f);
        int clipW = Math.max(1, (int) Math.ceil(areaX + areaWidth) - clipX);
        int clipH = Math.max(1, (int) Math.ceil(textY - fontSize + 2f + areaHeight) - clipY);
        r.pushClipRect(clipX, clipY, clipW, clipH);
        if (maxScroll > 1f) {
            float offset = getScrollOffset(key, textWidth, areaWidth, now);
            float cycleWidth = textWidth + SCROLL_GAP;
            r.text(font, textX - offset, textY, fontSize, text, color);
            r.text(font, textX - offset + cycleWidth, textY, fontSize, text, color);
        } else {
            scrollOffsets.remove(key);
            scrollUpdateTimes.remove(key);
            scrollVisibleTimes.remove(key);
            r.text(font, textX, textY, fontSize, text, color);
        }
        r.popClipRect();
    }

    /** Static single-line text truncated with an ellipsis to fit the area (no marquee/clipping surprises). */
    public static void renderFittedText(Renderer2D r, FontObject font, String text, float textX, float textY, float fontSize, int color, float areaWidth) {
        String shown = text;
        if (areaWidth > 4f && r.measureText(font, text, fontSize).width > areaWidth) {
            while (shown.length() > 1 && r.measureText(font, shown + "…", fontSize).width > areaWidth) {
                shown = shown.substring(0, shown.length() - 1);
            }
            shown = shown + "…";
        }
        r.text(font, textX, textY, fontSize, shown, color);
    }

    public static void renderAnimatedScrollingText(Renderer2D r, FontObject font, String key,
                                                   String text, float textX, float textY,
                                                   float fontSize, int color, float areaX,
                                                   float areaWidth, float areaHeight) {
        float textWidth = r.measureText(font, text, fontSize).width;
        float maxScroll = Math.max(0f, textWidth - areaWidth);
        long now = System.currentTimeMillis();
        float clipY = textY - fontSize + 2f;
        r.pushClipRect(areaX, clipY, Math.max(1f, areaWidth), Math.max(1f, areaHeight));
        if (maxScroll > 1f) {
            float offset = getScrollOffset(key, textWidth, areaWidth, now);
            float cycleWidth = textWidth + SCROLL_GAP;
            r.animatedString(font, key + "_animated", textX - offset, textY, fontSize, text, color,
                    areaX, clipY, Math.max(1f, areaWidth), Math.max(1f, areaHeight), 8f);
            r.animatedString(font, key + "_animated_copy", textX - offset + cycleWidth,
                    textY, fontSize, text, color, areaX, clipY,
                    Math.max(1f, areaWidth), Math.max(1f, areaHeight), 8f);
        } else {
            scrollOffsets.remove(key);
            scrollUpdateTimes.remove(key);
            scrollVisibleTimes.remove(key);
            AnimatedString.reset(key + "_animated_copy");
            r.animatedString(font, key + "_animated", textX, textY, fontSize, text, color,
                    areaX, clipY, Math.max(1f, areaWidth), Math.max(1f, areaHeight), 8f);
        }
        r.popClipRect();
    }

    public static void resetAnimatedScrollingText(String key) {
        AnimatedString.reset(key + "_animated");
        AnimatedString.reset(key + "_animated_copy");
    }

    public static void beginDeferredTooltips() {
        autoFlyTooltipSeen = false;
        autoFlyTooltipHovered = false;
    }

    public static void renderDeferredTooltips(Renderer2D renderer, float alpha) {
        AUTO_FLY_TOOLTIP_ANIMATION.update();
        AUTO_FLY_TOOLTIP_ANIMATION.run(
                autoFlyTooltipSeen && autoFlyTooltipHovered ? 1.0 : 0.0,
                autoFlyTooltipSeen && autoFlyTooltipHovered ? 0.18 : 0.14,
                Easings.CUBIC_OUT, true);

        float progress = Math.max(0.0f, Math.min(
                1.0f, AUTO_FLY_TOOLTIP_ANIMATION.get()));
        if (progress <= 0.002f) return;

        renderAutoFlyWarningTooltip(
                renderer,
                autoFlyTooltipRowX, autoFlyTooltipRowY, autoFlyTooltipRowW,
                autoFlyTooltipBugX, autoFlyTooltipBugY,
                progress, alpha * autoFlyTooltipAlpha);
    }

    private static void renderAutoFlyWarningTooltip(
            Renderer2D renderer,
            float rowX, float rowY, float rowW,
        float bugX, float bugY,
        float progress, float alpha) {
        if (progress <= 0.002f) return;

        String warningText = "Риск блокировки";
        String detailText = " рекомендуется только для HvH";
        float fontSize = 10.3f;
        float bugSize = 7.0f;
        float contentGap = 5.0f;
        float textGap = 2.5f;
        float warningW = renderer.measureText(
                FontRegistry.SU_MEDIUM, warningText, fontSize).width;
        float detailW = renderer.measureText(
                FontRegistry.SU_MEDIUM, detailText, fontSize).width;
        float contentW = bugSize + contentGap + warningW + textGap + detailW;
        float tooltipW = contentW + 40.0f;
        float tooltipH = 19.0f;
        float tooltipX = rowX + (rowW - tooltipW) * 0.5f;
        float tooltipY = rowY - tooltipH - 3.0f + (1.0f - progress) * 2.0f;
        float opacity = alpha * progress;
        float corner = 4.5f;

        renderer.shadow(
                tooltipX + 1.0f, tooltipY + 1.0f,
                tooltipW - 2.0f, tooltipH - 2.0f,
                corner, 7.0f, 0.75f,
                ColorUtil.getColor(2, 2, 4, (int)(82 * opacity)));
        renderer.rect(
                tooltipX, tooltipY, tooltipW, tooltipH,
                corner, ColorUtil.getColor(10, 10, 12, (int)(250 * opacity)));
        ClickGuiSurface.renderThemeTint(
                renderer, tooltipX, tooltipY,
                tooltipW, tooltipH, corner,
                ThemeModule.getCurrentTheme(), opacity);

        float contentX = tooltipX + (tooltipW - contentW) * 0.5f;
        float bugDrawY = tooltipY + (tooltipH - bugSize) * 0.5f;
        float textY = tooltipY + tooltipH * 0.5f + 3.2f;
        renderer.drawImageHighQuality(
                AUTO_FLY_BUG_TEXTURE,
                contentX, bugDrawY,
                bugSize, bugSize,
                ColorUtil.getColor(224, 224, 224, (int)(255 * opacity)));
        renderer.text(
                FontRegistry.SU_MEDIUM,
                contentX + bugSize + contentGap, textY,
                fontSize, warningText,
                ColorUtil.getColor(255, 92, 102, (int)(250 * opacity)));
        renderer.text(
                FontRegistry.SU_MEDIUM,
                contentX + bugSize + contentGap + warningW + textGap, textY,
                fontSize, detailText,
                ColorUtil.replAlpha(-1, (int)(175 * opacity)));
    }

    public static float getSettingHeight(Renderer2D r, Setting<?> setting) {
        return getSettingHeight(r, setting, 135);
    }

    public static float getSettingHeight(Renderer2D r, Setting<?> setting, float w) {
        float visibility = setting.getVisibility();
        if (visibility <= 0.001f) return 0f;
        return getRawSettingHeight(r, setting, w) * visibility;
    }

    private static List<String> booleanDescriptionLines(Renderer2D r, BooleanSetting setting, float w) {
        List<String> lines = new ArrayList<>();
        if (setting.description == null || setting.description.isBlank()) return lines;

        float textWidth = Math.max(1f, w - PAD * 2f - BOOLEAN_TOGGLE_W - 5f);
        for (String paragraph : setting.description.trim().split("\\R", -1)) {
            if (paragraph.isBlank()) {
                lines.add("");
                continue;
            }

            StringBuilder line = new StringBuilder();
            for (String word : paragraph.trim().split("\\s+")) {
                String candidate = line.isEmpty() ? word : line + " " + word;
                if (!line.isEmpty()
                        && r.measureText(FontRegistry.SU_MEDIUM, candidate,
                        BOOLEAN_DESCRIPTION_FONT).width > textWidth) {
                    lines.add(line.toString());
                    line.setLength(0);
                    line.append(word);
                } else {
                    if (!line.isEmpty()) line.append(' ');
                    line.append(word);
                }
            }
            if (!line.isEmpty()) lines.add(line.toString());
        }
        return lines;
    }

    private static float booleanSettingHeight(Renderer2D r, BooleanSetting setting, float w) {
        int descriptionLineCount = booleanDescriptionLines(r, setting, w).size();
        return descriptionLineCount == 0
                ? 13f
                : 14f + descriptionLineCount * BOOLEAN_DESCRIPTION_LINE_H;
    }

    private static float getRawSettingHeight(Renderer2D r, Setting<?> setting, float w) {
        if (setting instanceof NoneSetting) return ((NoneSetting) setting).get();
        if (setting instanceof ButtonSetting) return 17;
        if (setting instanceof SubCategorySetting) return 20;
        if (setting instanceof TitleSetting) return TITLE_HEIGHT;
        if (setting instanceof BooleanSetting bs) return booleanSettingHeight(r, bs, w);
        if (setting instanceof SliderSetting) return 18;
        if (setting instanceof RangeSliderSetting) return 14;
        if (setting instanceof BindSettings) return 12;
        if (setting instanceof StringSetting) return 28;
        if (setting instanceof HueSetting hs) {
            return C_HUE_PREVIEW_H
                    + hueExpandedExtra() * (CompactGuiScreen.remoteRender
                            ? (hs.opened ? 1.0f : 0.0f)
                            : hs.openAnimation.get()) + 5f;
        }
        if (setting instanceof ModeSetting ms) {
            return vesence.ui.clickgui.compact.client.CompactGuiRenderClientSetting.dropdownHeight(r, ms, w);
        }
        if (setting instanceof MultiBooleanSetting mbs) {
            return vesence.ui.clickgui.compact.client.CompactGuiRenderClientSetting.dropdownHeight(r, mbs, w);
        }
        if (setting instanceof ThemeSetting ts) {
            float cx = PAD;
            float cy = 11;
            float bs = 8;
            float sp = 3;
            for (Theme t : ts.themes) {
                if (cx + bs > w) { cx = PAD; cy += bs + sp; }
                cx += bs + sp;
            }
            return cy + bs + 3;
        }
        return 0;
    }

    public static float renderSetting(
            Renderer2D r, Setting<?> setting,
            float x, float y, float w,
            int mouseX, int mouseY,
            int outlineColor, int mainColor, int mainColor6, int mainColor40,
            int textColor, float alpha
    ) {
        float visibility = setting.getVisibility();
        if (visibility <= 0.001f) return 0f;
        float rawHeight = getRawSettingHeight(r, setting, w);
        float drawY = y + (1f - visibility) * Math.min(5f, rawHeight * 0.25f);
        float layerPadding = 8f;
        r.drawBlurredLayer(x - layerPadding, drawY - layerPadding,
                w + layerPadding * 2f, rawHeight + layerPadding * 2f,
                8f * (1f - visibility), visibility,
                () -> renderSettingContent(r, setting, x, drawY, w, mouseX, mouseY,
                        outlineColor, mainColor, mainColor6, mainColor40, textColor, alpha));
        return rawHeight * visibility;
    }

    private static float renderSettingContent(
            Renderer2D r, Setting<?> setting,
            float x, float y, float w,
            int mouseX, int mouseY,
            int outlineColor, int mainColor, int mainColor6, int mainColor40,
            int textColor, float alpha
    ) {
        r.pushAlpha(alpha);
        float h = 0;
        float ry = y;

        if (setting instanceof NoneSetting) {
            h = ((NoneSetting) setting).get();

        } else if (setting instanceof ButtonSetting button) {
            float buttonX = x + PAD;
            float buttonY = ry;
            // Size the pill to the label instead of stretching across the whole row.
            float labelW = r.measureText(FontRegistry.SU_MEDIUM, Lang.tr(button.name), 14f).width;
            float buttonW = Math.min(w - PAD * 2f, Math.max(42f, labelW + 20f));
            float buttonH = 15f;
            boolean hovered = CompactGuiRender.isHovered(mouseX, mouseY,
                    buttonX, buttonY, buttonW, buttonH);
            if (CompactGuiScreen.remoteRender) button.hoverAnimation.set(0.0);
            else {
                button.hoverAnimation.update();
                button.hoverAnimation.run(hovered ? 1.0 : 0.0,
                        0.2, Easings.CUBIC_OUT, true);
            }
            float hover = CompactGuiScreen.remoteRender ? 0.0f
                    : Math.max(0f, Math.min(1f, button.hoverAnimation.get()));

            int glow = ColorUtil.theme((int) (28 * alpha * hover));
            // HUD/GUI panel look: dark translucent fill, thin accent outline on hover.
            r.rect(buttonX, buttonY, buttonW, buttonH, 4f,
                    ColorUtil.overCol(
                            ColorUtil.replAlpha(-16777216, (int) (95 * alpha)),
                            ColorUtil.theme((int) (55 * alpha)), hover));
            r.rectOutline(buttonX, buttonY, buttonW, buttonH, 4f,
                    ColorUtil.overCol(
                            ColorUtil.replAlpha(-1, (int) (26 * alpha)),
                            ColorUtil.theme((int) (170 * alpha)), hover), 0.35f);
            r.textCenter(FontRegistry.SU_MEDIUM, buttonX + buttonW * 0.5f,
                    buttonY + 10.25f, 14f, Lang.tr(button.name),
                    ColorUtil.overCol(
                            ColorUtil.replAlpha(-1, (int) (175 * alpha)),
                            ColorUtil.replAlpha(-1, (int) (255 * alpha)), hover));
            h = 17;

        } else if (setting instanceof SubCategorySetting sc) {
            float titleSize = 19f;
            float titleWidth = r.measureText(FontRegistry.SF_SEMI, sc.name.toUpperCase(), titleSize).width;
            int bright = ColorUtil.replAlpha(-1, (int) (alpha * 245));
            int muted = ColorUtil.replAlpha(ColorUtil.getColor(150, 150, 150), (int) (alpha * 210));
            float lineX = x + PAD + titleWidth + 9;
            float lineW = x + w - PAD - lineX;
            if (lineW > 3) {
                r.gradient(lineX, ry + 10, lineW, 1.5f, 3,
                        ColorUtil.replAlpha(-1, (int) (alpha * 25)),ColorUtil.replAlpha(-1, (int) (alpha * 1)),
                        ColorUtil.replAlpha(-1, (int) (alpha * 25)),ColorUtil.replAlpha(-1, (int) (alpha * 1)));
            }
            r.text(FontRegistry.SF_SEMI, x + PAD + 2, ry + 14, titleSize, sc.name.toUpperCase(),
                    new int[]{bright, muted}, 5);
            h = 30;

        } else if (setting instanceof TitleSetting ts) {
            float tw = r.measureText(FontRegistry.SU_MEDIUM, ts.name, TITLE_FONT, -0.2f).width + 4f;
            float tx = x + w / 2f;
            float ty = ry + TITLE_HEIGHT * 0.5f;
            float ly = ty - 0.4f;
            float gap = 5f;
            float lx1 = x + PAD;
            float lw1 = (w / 2f) - (tw / 2f) - gap - PAD;
            if (lw1 > 0) {
                ANIMATED_GRADIENT_RECT.draw(r, lx1, ly, lw1, 1.25f, 2f,
                        Renderer2D.ColorUtil.getClientColor(), ColorUtil.multDark(Renderer2D.ColorUtil.getClientColor(), 0.4f),
                        alpha * 195f / 255f);
            }
            float rx2 = tx + (tw / 2f) + gap;
            float rw2 = (x + w - PAD) - rx2;
            if (rw2 > 0) {
                ANIMATED_GRADIENT_RECT.draw(r, rx2, ly, rw2, 1.25f, 2f,
                        Renderer2D.ColorUtil.getClientColor(), ColorUtil.multDark(Renderer2D.ColorUtil.getClientColor(), 0.4f),
                        alpha * 195f / 255f);
            }
            r.textCenter(FontRegistry.SU_MEDIUM, tx, ty + 2.25f, TITLE_FONT, ts.name,
                    ColorUtil.replAlpha(-1, (int)(alpha * 230)), -0.2f);
            h = TITLE_HEIGHT;

        } else if (setting instanceof BooleanSetting bs) {
            boolean val = bs.get();
            boolean dangerousAutoFly = AUTO_FLY_SETTING_NAME.equalsIgnoreCase(setting.name);
            float toggleW = BOOLEAN_TOGGLE_W;
            float toggleH = BOOLEAN_TOGGLE_H;
            float cbx = x + w - PAD - toggleW;
            float booleanHeight = booleanSettingHeight(r, bs, w);
            float cby = ry + (booleanHeight - toggleH) * 0.5f;
            int warningRed = ColorUtil.getColor(255, 70, 84, (int)(255 * alpha));
            if (dangerousAutoFly) {
                r.rect(x, ry, w, booleanHeight, 4f,
                        ColorUtil.getColor(255, 55, 70, (int)(7 * alpha)));
            }
            if (CompactGuiScreen.remoteRender) bs.anim.set(val ? 1.0 : 0.0);
            else {
                bs.anim.update();
                bs.anim.run(val ? 1.0 : 0.0, 0.4F, Easings.BACK_OUT, true);
            }
            float anim = CompactGuiScreen.remoteRender
                    ? (val ? 1.0f : 0.0f) : (float) bs.anim.get();
            int trackOutline = ColorUtil.overCol(
                    ColorUtil.replAlpha(-1, (int)(25 * alpha)),
                    ColorUtil.replAlpha(Renderer2D.ColorUtil.getClientColor(), (int)(0 * alpha)), anim);
            int toggleOff = dangerousAutoFly
                    ? ColorUtil.getColor(255, 70, 84, (int)(75 * alpha))
                    : ColorUtil.replAlpha(-1, (int)(20 * alpha));
            int toggleOn = dangerousAutoFly
                    ? warningRed
                    : ColorUtil.theme((int)(255 * alpha));
            r.rect(cbx, cby, toggleW, toggleH, 5,
                    ColorUtil.overCol(toggleOff, toggleOn, anim));

            float knobBaseW = 9;
            float knobBaseH = 6;
            float travel = (float) Math.sin(Math.PI * anim);
            float pull = 3.1f * travel;
            boolean movingRight = val;
            float knobW = knobBaseW + pull;
            float knobH = knobBaseH - travel * 0.7f;
            float knobBaseX = cbx + 3 + (toggleW - knobBaseW - 6) * anim;
            float knobX = movingRight ? knobBaseX - pull * 0.16f + 1 : knobBaseX - pull * 0.84f - 0.5f;
            float knobY = cby + (toggleH - knobH) / 2f;
            int knobCol = ColorUtil.overCol(
                    ColorUtil.replAlpha(-1, (int)(255 * alpha)),
                    ColorUtil.getColor(255, (int)(255 * alpha)),
                    anim
            );
            if (pull > 0.02f) {
                float trailX = movingRight ? knobBaseX - pull * 0.38f : knobBaseX + knobBaseW - pull * 0.62f;
                r.rect(trailX, cby + toggleH / 2f - 1.15f, pull * 0.72f, 2.3f, 1.15f,
                        ColorUtil.replAlpha(-1, (int) (70 * alpha * travel)));
            }
            r.rect(knobX, knobY, knobW, knobH, knobH / 2f, knobCol);

            float tsx = x + PAD + 17;
            float tsx2 = x + PAD;
            float taw = cbx - tsx - 5f;
            float taw2 = cbx - tsx2 - 5f;
            String scrollKey = "compact_bool_" + System.identityHashCode(setting);
            int settingIconColor = dangerousAutoFly
                    ? warningRed
                    : ColorUtil.theme((int)(255 * alpha));
            r.text(FontRegistry.SETTINGS, x + PAD + 1, ry + 10.5f, 21, "A", settingIconColor);
            int settingNameColor = dangerousAutoFly
                    ? ColorUtil.overCol(
                    ColorUtil.getColor(255, 96, 106, (int)(185 * alpha)),
                    warningRed, anim)
                    : ColorUtil.overCol(
                    ColorUtil.replAlpha(-1, (int)(100 * alpha)),
                    ColorUtil.replAlpha(-1, alpha), anim);
            renderFittedText(r, FontRegistry.SU_MEDIUM, Lang.tr(setting.name),
                    tsx, ry + 10, 14,
                    settingNameColor,
                    taw);

            if (dangerousAutoFly) {
                float bugSize = 8.0f;
                float nameWidth = r.measureText(FontRegistry.SU_MEDIUM, Lang.tr(setting.name), 14).width;
                float bugX = Math.min(tsx + nameWidth + 4.0f, cbx - 8.0f - 5.0f);
                float bugY = ry + 3.5f;
                boolean settingHovered = CompactGuiRender.isHovered(
                        mouseX, mouseY, x, ry, w, booleanHeight);
                r.drawImageHighQuality(
                        AUTO_FLY_BUG_TEXTURE,
                        bugX, bugY, bugSize, bugSize,
                        ColorUtil.getColor(224, 224, 224, (int)(255 * alpha)));

                autoFlyTooltipSeen = true;
                autoFlyTooltipHovered = settingHovered;
                autoFlyTooltipRowX = x;
                autoFlyTooltipRowY = ry;
                autoFlyTooltipRowW = w;
                autoFlyTooltipBugX = bugX;
                autoFlyTooltipBugY = bugY;
                autoFlyTooltipAlpha = alpha;
            }

            List<String> descriptionLines = booleanDescriptionLines(r, bs, w);
            int descriptionColor = ColorUtil.replAlpha(
                    ColorUtil.getColor(255, 255, 255), (int) (90 * alpha));
            for (int i = 0; i < descriptionLines.size(); i++) {
                renderScrollingText(r, FontRegistry.SU_MEDIUM,
                        scrollKey + "_description_" + i, Lang.tr(descriptionLines.get(i)),
                        tsx2, ry + 17.5f + i * BOOLEAN_DESCRIPTION_LINE_H,
                        BOOLEAN_DESCRIPTION_FONT, descriptionColor,
                        tsx2, taw2, BOOLEAN_DESCRIPTION_LINE_H + 3f);
            }
            h = booleanHeight;

        } else if (setting instanceof SliderSetting ss) {
            float sw = w - PAD * 2;
            float sy = ry + 12.5f;
            float sh = 4;
            Animation2 sa = GuiScreen.getSliderAnimation(ss);
            float tp = (float)((ss.current - ss.minimum) / (ss.maximum - ss.minimum));
            if (CompactGuiScreen.remoteRender) sa.set(tp);
            else {
                sa.update();
                sa.run(tp, 0.4, Easings.BACK_OUT, true);
            }
            float prog = CompactGuiScreen.remoteRender
                    ? Math.max(0f, Math.min(1f, tp))
                    : Math.max(0f, Math.min(1f, (float) sa.getValue()));
            float pw = sw * prog;
            boolean dragging = GuiScreen.activeSliderSetting == ss;
            Animation2 holdAnimation = GuiScreen.getSliderHoldAnimation(ss);
            if (CompactGuiScreen.remoteRender) holdAnimation.set(0.0);
            else {
                holdAnimation.update();
                holdAnimation.run(dragging ? 1.0 : 0.0,
                        0.14, Easings.CUBIC_OUT, true);
            }
            float hold = CompactGuiScreen.remoteRender ? 0.0f
                    : Math.max(0f, Math.min(1f, holdAnimation.get()));
            float expandedH = sh;
            float expandedY = sy - (expandedH - sh) * 0.5f;
            r.rect(x + PAD, expandedY, sw, expandedH, expandedH * 0.5f, ColorUtil.replAlpha(-1, (int)(15 * alpha)));
            r.gradient(x + PAD + 0.5f, expandedY + 0.3f, Math.max(0, pw - 1), expandedH - 0.6f, expandedH * 0.5f,
                    ColorUtil.theme((int) (255 * alpha)), ColorUtil.theme((int) (45 * alpha)),
                    ColorUtil.theme((int) (45 * alpha)),ColorUtil.theme((int) (255 * alpha)));
            float headW = 9 + 2 * hold;
            float headH = 8 + 1 * hold;
            float headY = expandedY - 2 - 0.5f * hold;
            float headRound = expandedH * 0.85f + 1 * hold;
            float headX = x + PAD + Math.max(0f, Math.min(sw - headW, pw - headW * 0.5f) - 2);
            r.rect(headX, headY, headW + 4, headH, headRound,
                    ColorUtil.replAlpha(-1, (int) (255 * alpha)));

            String vt;
            if (ss.editing) {
                boolean blink = System.currentTimeMillis() / 500L % 2L == 0L;
                vt = ss.editBuffer + (blink ? "_" : "");
            } else if (ss.percent) {
                vt = String.format("%.0f%%", ss.current);
            } else if (ss.increment >= 1.0) {
                vt = String.valueOf((int) Math.round(ss.current));
            } else {
                int d = Math.max(1, (int) Math.ceil(-Math.log10(ss.increment)));
                vt = String.format("%." + d + "f", ss.current);
            }
            float vtw = r.measureText(FontRegistry.INTER_SEMI, vt, LF).width;
            float vtwAnim = AnimatedText.width("ds_" + System.identityHashCode(ss));
            float staw = w - vtw - 17;
            r.text(FontRegistry.SETTINGS, x + PAD + 1, ry + 8.5f, 21, "B", ColorUtil.theme((int) (255 * alpha)));
            renderScrollingText(r, FontRegistry.SU_MEDIUM, "compact_slider_" + System.identityHashCode(setting), Lang.tr(setting.name), x + PAD + 16, ry + 7.5f, LF, ColorUtil.replAlpha(-1, alpha), x + PAD, staw, LF + 4);
            int sliderValueGrad = ColorUtil.theme((int) (255 * alpha));
            r.rect(x + sw - (vtwAnim + 6 / 2f) - 0.25f, y, vtwAnim + 6, 11, 3, ColorUtil.theme((int) (35 * alpha)));
            r.rectOutline(x + sw - (vtwAnim + 6 / 2f) - 0.25f, y, vtwAnim + 6, 11, 3, ColorUtil.theme((int) (45 * alpha)), 0.25f);
            if (ss.editing) {
                r.text(FontRegistry.INTER_SEMI, x + w - vtw - PAD - 3.25f, ry + 8, LF, vt, sliderValueGrad);
            } else {
                vesence.utils.render.text.AnimatedText.draw(r, FontRegistry.INTER_SEMI,
                        "ds_" + System.identityHashCode(ss), vt, x + w - PAD - 3.25f, ry + 8, LF,
                        sliderValueGrad, AnimatedText.ALIGN_RIGHT);
            }
            h = 12;

        } else if (setting instanceof RangeSliderSetting rs) {
            float sw = w - PAD * 2;
            float sy = ry + 11;
            float sh = 2.5f;
            double span = rs.maximum - rs.minimum;
            float fromProg = (float)((rs.valueFrom - rs.minimum) / span);
            float toProg = (float)((rs.valueTo - rs.minimum) / span);
            float fromX = x + PAD + sw * fromProg;
            float toX = x + PAD + sw * toProg;
            boolean dragging = GuiScreen.activeRangeSetting == rs;
            Animation2 holdAnimation = GuiScreen.getSliderHoldAnimation(rs);
            if (CompactGuiScreen.remoteRender) holdAnimation.set(0.0);
            else {
                holdAnimation.update();
                holdAnimation.run(dragging ? 1.0 : 0.0,
                        0.14, Easings.CUBIC_OUT, true);
            }
            float hold = CompactGuiScreen.remoteRender ? 0.0f
                    : Math.max(0f, Math.min(1f, holdAnimation.get()));
            float expandedH = sh + 3.0f * hold;
            float expandedY = sy - (expandedH - sh) * 0.5f;
            r.rect(x + PAD, expandedY, sw, expandedH, expandedH * 0.5f, ColorUtil.replAlpha(-1, (int)(15 * alpha)));
            ANIMATED_GRADIENT_RECT.draw(r, fromX, expandedY + 0.3f, Math.max(0, toX - fromX), expandedH - 0.6f, expandedH * 0.5f,
                    Renderer2D.ColorUtil.getClientColor(), Renderer2D.ColorUtil.getClientColor2(), alpha * 0.85f);
            float fromHandleW = 4.0f + (rs.draggingThumb == 1 ? 4.0f * hold : 0.0f);
            float toHandleW = 4.0f + (rs.draggingThumb == 2 ? 4.0f * hold : 0.0f);
            r.rect(fromX - fromHandleW * 0.5f, expandedY, fromHandleW, expandedH, expandedH * 0.5f, ColorUtil.replAlpha(-1, (int)(235 * alpha)));
            r.rect(toX - toHandleW * 0.5f, expandedY, toHandleW, expandedH, expandedH * 0.5f, ColorUtil.replAlpha(-1, (int)(235 * alpha)));
            String vt = formatRange(rs);
            float vtw = r.measureText(FontRegistry.SF_MEDIUM, vt, VF).width;
            float staw = w - vtw - 10;
            renderScrollingText(r, "compact_range_" + System.identityHashCode(setting), Lang.tr(setting.name), x + PAD, ry + 7, LF, ColorUtil.replAlpha(-1, alpha), x + PAD, staw, LF + 4);
            r.text(FontRegistry.SF_MEDIUM, x + w - vtw - PAD, ry + 7, VF, vt,
                    ColorUtil.replAlpha(Renderer2D.ColorUtil.getClientColor(), alpha));
            h = 12;

        } else if (setting instanceof ModeSetting ms) {
            h = vesence.ui.clickgui.compact.client.CompactGuiRenderClientSetting
                    .renderDropdown(r, ms, x, ry, w, mouseX, mouseY, 1f);

        } else if (setting instanceof BindSettings bs) {
            String dn = setting.name != null && !setting.name.isEmpty() ? Lang.tr(setting.name) : "KEY";
            String kt = bs.active ? "..." : bs.label();
            float ktw = r.measureText(FontRegistry.SU_MEDIUM, kt, 12).width;

            float maxBw = (w - PAD * 2) * 0.65f;
            float targetBw = Math.min(ktw + 7, maxBw);
            Animation2 widthAnimation = bindWidthAnimations.computeIfAbsent(bs, ignored -> {
                Animation2 animation = new Animation2();
                animation.set(targetBw);
                return animation;
            });
            widthAnimation.update();
            if (Math.abs(widthAnimation.getToValue() - targetBw) > 0.01) {
                widthAnimation.run(targetBw, 0.24, Easings.CUBIC_OUT);
            }
            float bw = Math.max(7f, widthAnimation.get());
            float bx = x + w - bw - 3;
            r.rect(bx, ry + 0.75f, bw, 11, 3.5f, ColorUtil.replAlpha(-1, (int)(3 * alpha)));
            r.rectOutline(bx, ry + 0.75f, bw, 11, 3.5f, ColorUtil.replAlpha(-1, (int)(13 * alpha)), 0.25f);

            r.pushClipRect((int)(bx + 2), (int)(ry - 1), (int)(bw - 4), 14);
            int bindColor = kt.contains("NONE")
                    ? ColorUtil.replAlpha(-1, (int)(100 * alpha))
                    : ColorUtil.replAlpha(-1, (int)(255 * alpha));
            Object bindAnimationKey = bindValueAnimationKeys.computeIfAbsent(bs, ignored -> new Object());
            r.animatedString(FontRegistry.SU_MEDIUM, bindAnimationKey,
                    bx + bw - 3.5f, ry + 8.75f, 12, kt, bindColor,
                    bx + 1f, ry - 1f, Math.max(1f, bw - 2f), 15f, 8f, "r");
            r.popClipRect();
            renderScrollingText(r, FontRegistry.SU_MEDIUM, "compact_bind_" + System.identityHashCode(setting), dn, x + PAD, ry + 10.5f, 14,
                    ColorUtil.replAlpha(-1, (int)(255 * alpha)), x + PAD, bx - x - PAD - 2, 13 + 4);
            h = 13;

        } else if (setting instanceof StringSetting sts) {
            float fw = w - PAD * 2;
            float fy = ry + 15f;
            float fh = 10;
            boolean active = GuiScreen.activeStringSetting == sts && sts.active;

            sts.activeAnim.update();
            sts.activeAnim.run(active ? 1.0 : 0.0, 0.25, Easings.CUBIC_OUT, true);
            float activeT = sts.activeAnim.get();
            int greyText = ColorUtil.getColor(135, 135, 135);
            int textCol = ColorUtil.replAlpha(ColorUtil.overCol(greyText, -1, activeT), alpha);

            renderScrollingText(r, FontRegistry.SU_MEDIUM,
                    "compact_string_name_" + System.identityHashCode(setting), Lang.tr(setting.name),
                    x + PAD, ry + 8f, 14, ColorUtil.replAlpha(-1, alpha),
                    x + PAD, w - PAD * 2, 17);
            r.rect(x + PAD, fy, fw, fh, 3,
                    ColorUtil.overCol(ColorUtil.replAlpha(-1, (int) (8 * alpha)),
                            ColorUtil.replAlpha(-1, (int) (14 * alpha)), sts.activeAnim.get()));
            r.rectOutline(x + PAD, fy, fw, fh, 4,
                    ColorUtil.overCol(ColorUtil.replAlpha(-1, (int) (10 * alpha)),
                            ColorUtil.replAlpha(-1, (int) (16 * alpha)), sts.activeAnim.get()), 0.5f);
            AnimatedTextField.render(r, sts, sts.input, "", active,
                    active && GuiScreen.textSelectAll,
                    x + PAD, fy + 1, fw, fh,
                    new AnimatedTextField.Style()
                            .font(FontRegistry.SF_MEDIUM)
                            .fontSize(14)
                            .letterSpacing(0f)
                            .padding(4f, 3f)
                            .baselineOffset(9f)
                            .textColor(textCol)
                            .caretColor(ColorUtil.replAlpha(-1, (int) (255 * alpha)))
                            .selectionColor(ColorUtil.replAlpha(Renderer2D.ColorUtil.getClientColor(), (int) (70 * alpha)))
                            .caret(0.65f, 7f, 1f)
                            .caretGlow(false)
                            .enterAnimation(2.8f, 180f)
                            .motion(24f, 20f));
            h = 18;

        } else if (setting instanceof HueSetting hs) {
            if (CompactGuiScreen.remoteRender) hs.openAnimation.set(hs.opened ? 1.0 : 0.0);
            else {
                hs.openAnimation.update();
                hs.openAnimation.run(hs.opened ? 1.0 : 0.0,
                        0.3, Easings.CUBIC_OUT);
            }
            float opened = CompactGuiScreen.remoteRender
                    ? (hs.opened ? 1.0f : 0.0f) : hs.openAnimation.get();

            float previewSize = 9f;
            renderScrollingText(r, FontRegistry.SU_MEDIUM,
                    "compact_hue_name_" + System.identityHashCode(setting), Lang.tr(setting.name),
                    x + PAD, ry + 10.5f, LF, ColorUtil.replAlpha(-1, alpha),
                    x + PAD, w - PAD * 2 - previewSize - PAD, LF + 4);
            float previewX = x + w - previewSize - PAD;
            r.rect(previewX, ry + 4f, previewSize, previewSize, 2.5f,
                    Renderer2D.ColorUtil.replAlpha(
                            hs.getColor().getRGB(), (int) (255 * alpha)));

            r.pushScale(opened, x + w * 0.5f, y + h * 0.5f);
            h = C_HUE_PREVIEW_H;
            if (opened > 0.01f) {
                r.pushAlpha(opened);
                float barX = x + PAD;
                float barW = w - PAD * 2f;
                float rounding = C_HUE_BAR_H * 0.5f;
                float hue = hs.getHue();
                int trackBackground =
                        ColorUtil.getColor(255, 255, 255, (int) (12 * alpha));
                int fullColor =
                        Color.getHSBColor(hue, hs.saturation, hs.brightness).getRGB();

                float hueY = hueBarY(ry, 0);
                r.rect(barX, hueY, barW, C_HUE_BAR_H,
                        rounding, trackBackground);
                r.drawImage(HUE_TEXTURE, barX, hueY, barW, C_HUE_BAR_H,
                        ColorUtil.replAlpha(-1, (int) (255 * alpha)),
                        false, rounding);
                drawHueBarHandle(r, barX, hueY, barW,
                        C_HUE_BAR_H, hue, alpha);

                float saturationY = hueBarY(ry, 1);
                r.rect(barX, saturationY, barW, C_HUE_BAR_H,
                        rounding, trackBackground);
                int saturationLeft =
                        Color.getHSBColor(hue, 0f, hs.brightness).getRGB();
                int saturationRight =
                        Color.getHSBColor(hue, 1f, hs.brightness).getRGB();
                r.gradient(barX, saturationY, barW, C_HUE_BAR_H, rounding,
                        ColorUtil.replAlpha(saturationLeft, (int) (255 * alpha)),
                        ColorUtil.replAlpha(saturationRight, (int) (255 * alpha)),
                        ColorUtil.replAlpha(saturationRight, (int) (255 * alpha)),
                        ColorUtil.replAlpha(saturationLeft, (int) (255 * alpha)));
                drawHueBarHandle(r, barX, saturationY, barW,
                        C_HUE_BAR_H, hs.saturation, alpha);

                float brightnessY = hueBarY(ry, 2);
                r.rect(barX, brightnessY, barW, C_HUE_BAR_H,
                        rounding, trackBackground);
                int brightnessLeft =
                        Color.getHSBColor(hue, hs.saturation, 0f).getRGB();
                int brightnessRight =
                        Color.getHSBColor(hue, hs.saturation, 1f).getRGB();
                r.gradient(barX, brightnessY, barW, C_HUE_BAR_H, rounding,
                        ColorUtil.replAlpha(brightnessLeft, (int) (255 * alpha)),
                        ColorUtil.replAlpha(brightnessRight, (int) (255 * alpha)),
                        ColorUtil.replAlpha(brightnessRight, (int) (255 * alpha)),
                        ColorUtil.replAlpha(brightnessLeft, (int) (255 * alpha)));
                drawHueBarHandle(r, barX, brightnessY, barW,
                        C_HUE_BAR_H, hs.brightness, alpha);

                float alphaY = hueBarY(ry, 3);
                r.rect(barX, alphaY, barW, C_HUE_BAR_H,
                        rounding, trackBackground);
                r.gradient(barX, alphaY, barW, C_HUE_BAR_H, rounding,
                        ColorUtil.replAlpha(fullColor, 0),
                        ColorUtil.replAlpha(fullColor, (int) (255 * alpha)),
                        ColorUtil.replAlpha(fullColor, (int) (255 * alpha)),
                        ColorUtil.replAlpha(fullColor, 0));
                drawHueBarHandle(r, barX, alphaY, barW,
                        C_HUE_BAR_H, hs.alpha, alpha);
                r.popAlpha();
                h += hueExpandedExtra() * opened;
            }
            r.popScale();

        } else if (setting instanceof MultiBooleanSetting mbs) {
            h = vesence.ui.clickgui.compact.client.CompactGuiRenderClientSetting
                    .renderDropdown(r, mbs, x, ry, w, mouseX, mouseY, 1f);

        } else if (setting instanceof ThemeSetting ts) {
            renderScrollingText(r, FontRegistry.SF_MEDIUM,
                    "compact_theme_name_" + System.identityHashCode(setting), Lang.tr(setting.name),
                    x + PAD, ry + 7, LF, ColorUtil.replAlpha(-1, alpha),
                    x + PAD, w - PAD * 2, LF + 4);
            float cx = x + PAD;
            float cy = ry + 13;
            float bs = 8;
            float sp = 3;
            Theme sel = ts.get();
            for (Theme theme : ts.themes) {
                if (cx + bs > x + w) { cx = x + PAD; cy += bs + sp; }
                boolean isSel = theme == sel;
                Animation2 ta = ts.themeAnimations.get(theme);
                if (ta != null && CompactGuiScreen.remoteRender) {
                    ta.set(isSel ? 1.0 : 0.0);
                } else if (ta != null) {
                    ta.update();
                    ta.run(isSel ? 1.0 : 0.0, 0.5, Easings.BACK_OUT, true);
                }
                float anim = CompactGuiScreen.remoteRender
                        ? (isSel ? 1.0f : 0.0f)
                        : (ta != null ? (float) ta.get() : (isSel ? 1.0f : 0.0f));
                int tc = theme.getMain().getRGB();
                r.gradient(cx, cy, bs, bs, 2.5f,
                        ColorUtil.replAlpha(tc, (int)(255 * alpha)),
                        ColorUtil.replAlpha(tc, (int)(255 * alpha)),
                        ColorUtil.replAlpha(tc, (int)(205 * alpha)),
                        ColorUtil.replAlpha(tc, (int)(205 * alpha)));

                cx += bs + sp;
            }
            h = cy - ry + bs;
        }

        r.popAlpha();
        return h;
    }

    private static void drawHueBarHandle(
            Renderer2D r, float barX, float barY, float barW, float barH,
            float progress, float alpha) {
        progress = Math.max(0f, Math.min(1f, progress));
        float handleSize = barH + 2f;
        float handleX = barX + progress * barW - handleSize * 0.5f;
        handleX = Math.max(barX - 1f,
                Math.min(barX + barW - handleSize + 1f, handleX));
        float handleY = barY + (barH - handleSize) * 0.5f;
        r.rect(handleX, handleY, handleSize, handleSize,
                handleSize * 0.5f,
                ColorUtil.replAlpha(-1, (int) (255 * alpha)));
        r.rectOutline(handleX, handleY, handleSize, handleSize,
                handleSize * 0.5f,
                ColorUtil.getColor(0, (int) (60 * alpha)), 1f);
    }

}
