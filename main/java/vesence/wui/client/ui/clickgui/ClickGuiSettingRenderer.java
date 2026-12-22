package vesence.wui.client.ui.clickgui;

import vesence.utils.lang.Lang;
import vesence.wui.api.utils.render.WContext;
import net.minecraft.client.util.math.MatrixStack;
import vesence.wui.api.utils.animation.AnimationUtils;
import vesence.wui.api.utils.color.ColorUtils;
import vesence.wui.api.utils.input.KeyBoardUtils;
import vesence.wui.api.utils.math.HoveringUtils;
import vesence.wui.api.utils.render.RenderUtils;
import vesence.wui.api.utils.render.fonts.msdf.Font;
import vesence.wui.api.utils.render.fonts.msdf.Fonts;
import vesence.wui.api.utils.scissor.ScissorUtils;
import vesence.wui.client.modules.Module;
import vesence.wui.client.modules.settings.Setting;
import vesence.wui.client.modules.settings.implement.ActionSetting;
import vesence.wui.client.modules.settings.implement.BindSetting;
import vesence.wui.client.modules.settings.implement.BooleanSetting;
import vesence.wui.client.modules.settings.implement.ColorSetting;
import vesence.wui.client.modules.settings.implement.FloatSetting;
import vesence.wui.client.modules.settings.implement.ListSetting;
import vesence.wui.client.modules.settings.implement.ModeSetting;
import vesence.wui.client.modules.settings.implement.TextSetting;

import java.util.List;

public class ClickGuiSettingRenderer {
    private static final float HOVER_SCROLL_OVERFLOW_THRESHOLD = 6.0f;

    public void render(WContext context, Module module, float panelX, float moduleY, float openProgress, int colorTheme, double mouseX, double mouseY, ClickGuiState state) {
        List<Setting> settings = module.getSettings();
        if (settings == null || settings.isEmpty() || openProgress <= 0.01f) {
            return;
        }

        float maxSettingHeight = ClickGuiLayout.calculateSettingsHeight(module);
        float settingsClipY = moduleY + ClickGuiLayout.SETTING_START_Y;
        float settingsClipHeight = maxSettingHeight * openProgress;

        ScissorUtils.push();
        ScissorUtils.setFromComponentCoordinates(panelX + ClickGuiLayout.MODULE_PADDING, settingsClipY, ClickGuiLayout.MODULE_INNER_WIDTH, settingsClipHeight);

        float settingYoffset = ClickGuiLayout.SETTING_START_Y;
        for (Setting setting : settings) {
            if (setting == null || !setting.visible()) {
                continue;
            }

            float settingY = moduleY + settingYoffset + ClickGuiLayout.SETTING_PADDING;
            int alpha = (int) (255 * openProgress);

            if (setting instanceof BooleanSetting booleanSetting) {
                renderBooleanSetting(context, panelX, settingY, alpha, colorTheme, mouseX, mouseY, booleanSetting, state);
                settingYoffset += ClickGuiLayout.BOOLEAN_HEIGHT;
            } else if (setting instanceof TextSetting textSetting) {
                renderTextSetting(context, panelX, settingY, alpha, colorTheme, mouseX, mouseY, textSetting, state);
                settingYoffset += ClickGuiLayout.TEXT_SETTING_HEIGHT;
            } else if (setting instanceof FloatSetting floatSetting) {
                renderFloatSetting(context, panelX, settingY, alpha, colorTheme, mouseX, mouseY, floatSetting, state);
                settingYoffset += ClickGuiLayout.FLOAT_HEIGHT;
            } else if (setting instanceof ModeSetting modeSetting) {
                renderModeSetting(context, panelX, settingY, alpha, colorTheme, mouseX, mouseY, modeSetting, state);
                settingYoffset += ClickGuiLayout.calculateModeSettingHeight(modeSetting);
            } else if (setting instanceof ListSetting listSetting) {
                renderListSetting(context, panelX, settingY, alpha, colorTheme, mouseX, mouseY, listSetting, state);
                settingYoffset += ClickGuiLayout.calculateListSettingHeight(listSetting);
            } else if (setting instanceof BindSetting bindSetting) {
                renderBindSetting(context, panelX, settingY, alpha, colorTheme, mouseX, mouseY, bindSetting, state);
                settingYoffset += ClickGuiLayout.BIND_HEIGHT;
            } else if (setting instanceof ActionSetting actionSetting) {
                renderActionSetting(context, panelX, settingY, alpha, colorTheme, mouseX, mouseY, actionSetting, state);
                settingYoffset += ClickGuiLayout.ACTION_SETTING_HEIGHT;
            } else if (setting instanceof ColorSetting colorSetting) {
                renderColorSetting(context, panelX, settingY, alpha, colorTheme, mouseX, mouseY, colorSetting, state);
                settingYoffset += ClickGuiLayout.calculateColorSettingHeight(colorSetting);
            }
        }

        ScissorUtils.pop();
    }

    private void renderActionSetting(WContext context, float panelX, float settingY, int alpha, int colorTheme,
                                     double mouseX, double mouseY, ActionSetting actionSetting, ClickGuiState state) {
        // Compact full-row button, label centred on both axes ("Open menu", "Start"/"Stop").
        // For this font the glyph box centre sits ~2.3px below the draw y (same offset as the
        // boolean labels vs their switch), so centre the box and shift up by that much.
        float boxX = panelX + ClickGuiLayout.SETTING_LEFT;
        float boxW = ClickGuiLayout.SETTING_RIGHT - ClickGuiLayout.SETTING_LEFT;
        float boxY = settingY - 1f;
        float boxH = ClickGuiLayout.ACTION_BOX_HEIGHT;
        String label = fitText(issue(13), Lang.tr(actionSetting.name()), boxW - 8f);
        boolean hovered = HoveringUtils.isHovered(mouseX, mouseY, boxX, boxY, boxW, boxH);
        // Glass button exactly like the GUI panels: real blur behind a translucent
        // tint, thin theme outline that brightens on hover.
        GuiSurface.panel(context.getMatrices(), boxX, boxY, boxW, boxH, 4f,
                hovered ? 170 : GuiSurface.PANEL_ALPHA, alpha / 255f, true);
        int outline = ColorUtils.setAlphaColor(colorTheme, Math.round(alpha * (hovered ? 0.85f : 0.35f)));
        RenderUtils.drawRoundedRectOutline(context.getMatrices(), boxX, boxY, boxW, boxH, 4f, 4f, 4f, 4f, 0.6f, outline);
        issue(13).drawCenteredString(context.getMatrices(), label, boxX + boxW * 0.5f,
                boxY + boxH * 0.5f - 2.5f,
                ColorUtils.setAlphaColor(-1, alpha));
    }

    /** Shortens text with ".." until it fits {@code maxWidth}; never draws outside its box. */
    private String fitText(Font font, String text, float maxWidth) {
        if (text == null || text.isEmpty() || maxWidth <= 0f || font.getWidth(text) <= maxWidth) {
            return text == null ? "" : text;
        }
        String cut = text;
        while (cut.length() > 1 && font.getWidth(cut + "..") > maxWidth) {
            cut = cut.substring(0, cut.length() - 1);
        }
        return cut + "..";
    }

    private void renderBooleanSetting(WContext context, float panelX, float settingY, int alpha, int colorTheme, double mouseX, double mouseY, BooleanSetting booleanSetting, ClickGuiState state) {
        AnimationUtils backgroundAnimation = state.getBooleanBackgroundAnimation(booleanSetting);
        AnimationUtils circleAnimation = state.getBooleanCircleAnimation(booleanSetting);
        backgroundAnimation.update(booleanSetting.isState() ? 1f : 0f);
        circleAnimation.update(booleanSetting.isState() ? 1f : 0f);

        float backgroundProgress = backgroundAnimation.getValue();
        float circleProgress = circleAnimation.getValue();

        boolean lightTheme = isLightColor(colorTheme);
        // White theme: disabled = black track with a white knob, enabled = white track
        // with a black knob. Other themes keep the theme-coloured track with a white knob.
        int offColor = lightTheme ? ColorUtils.rgb(16, 17, 22) : ColorUtils.darken(colorTheme, 0.05f);
        int onColor = lightTheme ? ColorUtils.rgb(245, 245, 248) : colorTheme;

        int r = (int) ((offColor >> 16 & 255) + ((onColor >> 16 & 255) - (offColor >> 16 & 255)) * backgroundProgress);
        int g = (int) ((offColor >> 8 & 255) + ((onColor >> 8 & 255) - (offColor >> 8 & 255)) * backgroundProgress);
        int b = (int) ((offColor & 255) + ((onColor & 255) - (offColor & 255)) * backgroundProgress);
        int a = (int) ((offColor >> 24 & 255) + ((onColor >> 24 & 255) - (offColor >> 24 & 255)) * backgroundProgress);
        int interpolatedColor = (a << 24) | (r << 16) | (g << 8) | b;

        float maxWidth = (panelX + 83f) - (panelX + ClickGuiLayout.SETTING_LEFT);
        drawStringWithHoverScroll(
                issue(13),
                context.getMatrices(),
                Lang.tr(booleanSetting.name()),
                panelX + ClickGuiLayout.SETTING_LEFT,
                settingY,
                maxWidth,
                getPrimarySettingColor(alpha),
                mouseX,
                mouseY,
                state,
                getSettingTextKey(booleanSetting)
        );

        RenderUtils.drawRoundedRect(
                context.getMatrices(),
                panelX + 85,
                settingY - 2,
                16,
                9,
                3.5f,
                ColorUtils.rgba((interpolatedColor >> 16) & 255, (interpolatedColor >> 8) & 255, interpolatedColor & 255, alpha)
        );

        float circleX = panelX + 89.5f + (circleProgress * 6.2f);
        int knobColor = lightTheme
                ? ColorUtils.interpolateColor(ColorUtils.rgba(255, 255, 255, alpha), ColorUtils.rgba(18, 18, 22, alpha), circleProgress)
                : ColorUtils.rgba(255, 255, 255, alpha);
        RenderUtils.drawRoundCircle(context.getMatrices(), circleX + 0.5f, settingY + 2.5f, 7, knobColor);
    }

    private void renderFloatSetting(WContext context, float panelX, float settingY, int alpha, int colorTheme, double mouseX, double mouseY, FloatSetting floatSetting, ClickGuiState state) {
        if (floatSetting.isActive()) {
            floatSetting.setValue(state.updateActiveSliderValue(floatSetting, mouseX));
        }

        AnimationUtils sliderAnimation = state.getSliderAnimation(floatSetting);
        sliderAnimation.update(state.getSliderPos(floatSetting));
        float animatedPos = sliderAnimation.getValue();

        String valueString = formatSliderValue(floatSetting);
        float valueX = panelX + ClickGuiLayout.SETTING_RIGHT - issue(12).getWidth(valueString);
        float nameMaxWidth = (valueX - 4f) - (panelX + ClickGuiLayout.SETTING_LEFT);

        drawStringWithHoverScroll(
                issue(12),
                context.getMatrices(),
                Lang.tr(floatSetting.name()),
                panelX + ClickGuiLayout.SETTING_LEFT,
                settingY + 1,
                nameMaxWidth,
                getPrimarySettingColor(alpha),
                mouseX,
                mouseY,
                state,
                getSettingTextKey(floatSetting)
        );

        issue(12).drawString(context.getMatrices(), valueString, valueX, settingY + 1, ColorUtils.setAlphaColor(colorTheme, alpha));

        int sliderBackgroundColor = ColorUtils.setAlphaColor(ColorUtils.darken(colorTheme, 0.2f), alpha);
        RenderUtils.drawRoundedRect(context.getMatrices(), panelX + ClickGuiLayout.SETTING_LEFT, settingY + 9, ClickGuiLayout.SLIDER_WIDTH, 4.5f, 1.25f, sliderBackgroundColor);

        int sliderFillColor = ColorUtils.setAlphaColor(colorTheme, alpha);
        RenderUtils.drawRoundedRect(context.getMatrices(), panelX + ClickGuiLayout.SETTING_LEFT, settingY + 9, animatedPos * ClickGuiLayout.SLIDER_WIDTH, 4.5f, 1.25f, sliderFillColor);
        RenderUtils.drawRoundCircle(context.getMatrices(), panelX + ClickGuiLayout.SETTING_LEFT + animatedPos * ClickGuiLayout.SLIDER_WIDTH, settingY + 11.25f, 6, ColorUtils.setAlphaColor(-1, alpha));
    }

    private void renderTextSetting(WContext context, float panelX, float settingY, int alpha, int colorTheme, double mouseX, double mouseY, TextSetting textSetting, ClickGuiState state) {
        String value = textSetting.get() == null ? "" : textSetting.get();
        boolean editing = state.getEditingTextSetting() == textSetting;
        // Stacked layout: label on its own line, input field below across the full row width.
        // The "..." placeholder disappears as soon as the box is focused; long values show their tail.
        float rowWidth = ClickGuiLayout.SETTING_RIGHT - ClickGuiLayout.SETTING_LEFT;
        float boxWidth = rowWidth;
        float boxX = panelX + ClickGuiLayout.SETTING_LEFT;

        drawStringWithHoverScroll(
                issue(13),
                context.getMatrices(),
                Lang.tr(textSetting.name()),
                panelX + ClickGuiLayout.SETTING_LEFT,
                settingY,
                rowWidth,
                getPrimarySettingColor(alpha),
                mouseX,
                mouseY,
                state,
                getSettingTextKey(textSetting)
        );

        float boxY = settingY + 12f;
        float boxH = ClickGuiLayout.TEXT_BOX_HEIGHT;
        int background = ColorUtils.setAlphaColor(ColorUtils.darken(colorTheme, 0.15f), alpha);
        int textColor = ColorUtils.setAlphaColor(-1, alpha);
        // Editing is shown with a theme outline around the dark box, not a solid bright fill.
        if (editing) {
            RenderUtils.drawRoundedRect(context.getMatrices(), boxX - 0.7f, boxY - 0.7f,
                    boxWidth + 1.4f, boxH + 1.4f, 3.7f, ColorUtils.setAlphaColor(colorTheme, alpha));
        }
        RenderUtils.drawRoundedRect(context.getMatrices(), boxX, boxY, boxWidth, boxH, 3f, background);

        String shown;
        if (value.isEmpty()) {
            shown = editing ? "" : "...";
        } else {
            shown = value;
            while (!shown.isEmpty() && issue(12).getWidth(shown) > boxWidth - 10f) {
                shown = shown.substring(1);
            }
        }
        float textY = boxY + boxH * 0.5f - 2.3f;
        ScissorUtils.push();
        ScissorUtils.setFromComponentCoordinates(boxX + 1f, boxY, boxWidth - 2f, boxH);
        issue(12).drawString(context.getMatrices(), shown, boxX + 4f, textY, textColor);
        if (editing && (System.currentTimeMillis() / 500L) % 2L == 0L) {
            float caretX = boxX + 4f + issue(12).getWidth(shown) + 1f;
            RenderUtils.drawRoundedRect(context.getMatrices(), caretX, boxY + 3f, 1.2f, boxH - 6f, 0.6f,
                    ColorUtils.setAlphaColor(-1, alpha));
        }
        ScissorUtils.pop();
    }

    private void renderModeSetting(WContext context, float panelX, float settingY, int alpha, int colorTheme, double mouseX, double mouseY, ModeSetting modeSetting, ClickGuiState state) {
        boolean expanded = ClickGuiLayout.isExpanded(modeSetting);
        String arrow = expanded ? "  v" : "  >";
        String currentValue = Lang.tr(modeSetting.getCurrent());
        float rowWidth = ClickGuiLayout.SETTING_RIGHT - ClickGuiLayout.SETTING_LEFT;
        float arrowWidth = issue(12).getWidth(arrow);
        // Disjoint boxes: the label gets the left part, the value (right-aligned, ".." when long)
        // the right part. Two marquees used to slide into each other and overlap.
        float valueBoxW = rowWidth * 0.44f;
        float valueBoxX = panelX + ClickGuiLayout.SETTING_RIGHT - arrowWidth - valueBoxW;
        float nameMax = (valueBoxX - 4f) - (panelX + ClickGuiLayout.SETTING_LEFT);
        drawStringWithHoverScroll(
                issue(12),
                context.getMatrices(),
                Lang.tr(modeSetting.name()),
                panelX + ClickGuiLayout.SETTING_LEFT,
                settingY + 1,
                nameMax,
                getPrimarySettingColor(alpha),
                mouseX,
                mouseY,
                state,
                getSettingTextKey(modeSetting)
        );

        int valueColor = ColorUtils.setAlphaColor(colorTheme, alpha);
        float arrowX = panelX + ClickGuiLayout.SETTING_RIGHT - arrowWidth;
        String shownValue = fitText(issue(12), currentValue, valueBoxW);
        float shownW = issue(12).getWidth(shownValue);
        issue(12).drawString(context.getMatrices(), shownValue, valueBoxX + (valueBoxW - shownW), settingY + 1, valueColor);
        issue(12).drawString(context.getMatrices(), arrow, arrowX, settingY + 1, valueColor);
        float openProgress = ClickGuiLayout.expansion(modeSetting);
        if (openProgress <= 0.01f) {
            return;
        }
        int optAlpha = (int) (alpha * openProgress);
        ScissorUtils.push();
        ScissorUtils.setFromComponentCoordinates(panelX + ClickGuiLayout.MODULE_PADDING, settingY - 2, ClickGuiLayout.MODULE_INNER_WIDTH, ClickGuiLayout.calculateModeSettingHeight(modeSetting));
        float modeY = settingY + ClickGuiLayout.MODE_HEADER_HEIGHT;
        for (String mode : modeSetting.getMods()) {
            boolean selected = modeSetting.getCurrent().equals(mode);
            AnimationUtils animation = state.getModeAnimation(getModeKey(modeSetting, mode), selected);
            animation.update(selected ? 1f : 0f);
            float progress = animation.getValue();

            // Selection dot beside the option: big enough to see at a glance, with a
            // glow halo (white core on dark themes, dark core on the white theme).
            int dotCore = isLightColor(colorTheme) ? ColorUtils.rgb(20, 20, 25) : -1;
            int dotGlow = ColorUtils.setAlphaColor(dotCore, (int) (optAlpha * 0.30f * progress));
            int dotColor = ColorUtils.setAlphaColor(dotCore,
                    (int) (optAlpha * (0.35f + 0.65f * progress)));
            float dotSize = 6.0f * (0.35f + 0.65f * progress);
            int modeTextColor = ColorUtils.interpolateColor(getSecondarySettingColor(optAlpha), getPrimarySettingColor(optAlpha), progress);

            Marquee.draw(issue(13), context.getMatrices(), Lang.tr(mode), panelX + ClickGuiLayout.SETTING_LEFT, modeY,
                    (panelX + 90f) - (panelX + ClickGuiLayout.SETTING_LEFT), modeTextColor);
            RenderUtils.drawRoundCircle(context.getMatrices(), panelX + 96, modeY + 3, dotSize * 2.3f, dotGlow);
            RenderUtils.drawRoundCircle(context.getMatrices(), panelX + 96, modeY + 3, dotSize, dotColor);

            modeY += ClickGuiLayout.OPTION_HEIGHT;
        }
        ScissorUtils.pop();
    }

    private void renderListSetting(WContext context, float panelX, float settingY, int alpha, int colorTheme, double mouseX, double mouseY, ListSetting listSetting, ClickGuiState state) {
        boolean expanded = ClickGuiLayout.isExpanded(listSetting);
        int enabledCount = 0;
        int totalCount = 0;
        for (BooleanSetting entry : listSetting.getSettings()) {
            if (!entry.visible()) continue;
            totalCount++;
            if (entry.isState()) enabledCount++;
        }
        String summary = enabledCount + "/" + totalCount + (expanded ? "  v" : "  >");
        float rowWidth = ClickGuiLayout.SETTING_RIGHT - ClickGuiLayout.SETTING_LEFT;
        float summaryW = issue(12).getWidth(summary);
        drawStringWithHoverScroll(
                issue(12),
                context.getMatrices(),
                Lang.tr(listSetting.name()),
                panelX + ClickGuiLayout.SETTING_LEFT,
                settingY + 1,
                rowWidth - summaryW - 4f,
                getPrimarySettingColor(alpha),
                mouseX,
                mouseY,
                state,
                getSettingTextKey(listSetting)
        );
        issue(12).drawString(context.getMatrices(), summary, panelX + ClickGuiLayout.SETTING_RIGHT - summaryW, settingY + 1, ColorUtils.setAlphaColor(colorTheme, alpha));
        float openProgress = ClickGuiLayout.expansion(listSetting);
        if (openProgress <= 0.01f) {
            return;
        }
        int optAlpha = (int) (alpha * openProgress);
        ScissorUtils.push();
        ScissorUtils.setFromComponentCoordinates(panelX + ClickGuiLayout.MODULE_PADDING, settingY - 2, ClickGuiLayout.MODULE_INNER_WIDTH, ClickGuiLayout.calculateListSettingHeight(listSetting));
        float listY = settingY + ClickGuiLayout.MODE_HEADER_HEIGHT;
        for (BooleanSetting entry : listSetting.getSettings()) {
            if (!entry.visible()) {
                continue;
            }

            boolean selected = entry.isState();
            AnimationUtils animation = state.getListAnimation(getListKey(listSetting, entry), selected);
            animation.update(selected ? 1f : 0f);
            float progress = animation.getValue();

            // Selection dot beside the option: big enough to see at a glance, with a
            // glow halo (white core on dark themes, dark core on the white theme).
            int dotCore = isLightColor(colorTheme) ? ColorUtils.rgb(20, 20, 25) : -1;
            int dotGlow = ColorUtils.setAlphaColor(dotCore, (int) (optAlpha * 0.30f * progress));
            int dotColor = ColorUtils.setAlphaColor(dotCore,
                    (int) (optAlpha * (0.35f + 0.65f * progress)));
            float dotSize = 6.0f * (0.35f + 0.65f * progress);
            int listTextColor = ColorUtils.interpolateColor(getSecondarySettingColor(optAlpha), getPrimarySettingColor(optAlpha), progress);

            drawStringWithHoverScroll(
                    issue(13),
                    context.getMatrices(),
                    Lang.tr(entry.name()),
                    panelX + ClickGuiLayout.SETTING_LEFT,
                    listY,
                    (panelX + 83f) - (panelX + ClickGuiLayout.SETTING_LEFT),
                    listTextColor,
                    mouseX,
                    mouseY,
                    state,
                    getListKey(listSetting, entry) + "_text"
            );
            RenderUtils.drawRoundCircle(context.getMatrices(), panelX + 96, listY + 3, dotSize * 2.3f, dotGlow);
            RenderUtils.drawRoundCircle(context.getMatrices(), panelX + 96, listY + 3, dotSize, dotColor);

            listY += ClickGuiLayout.OPTION_HEIGHT;
        }
        ScissorUtils.pop();
    }

    /** True for near-white theme colors (the white / Black & White themes). */
    static boolean isLightColor(int color) {
        int r = (color >> 16) & 255;
        int g = (color >> 8) & 255;
        int b = color & 255;
        return (r * 0.299f + g * 0.587f + b * 0.114f) > 200f;
    }

    private void renderColorSetting(WContext context, float panelX, float settingY, int alpha, int colorTheme, double mouseX, double mouseY, ColorSetting colorSetting, ClickGuiState state) {
        state.updateColorDrag(colorSetting, mouseX, mouseY);
        float rowW = ClickGuiLayout.SETTING_RIGHT - ClickGuiLayout.SETTING_LEFT;
        float boxX = panelX + ClickGuiLayout.SETTING_LEFT;
        float swatchW = 20f;
        float swatchH = 9f;
        float swatchX = panelX + ClickGuiLayout.SETTING_RIGHT - swatchW;
        float swatchY = settingY - 1f;

        drawStringWithHoverScroll(
                issue(12),
                context.getMatrices(),
                Lang.tr(colorSetting.name()),
                boxX,
                settingY + 1,
                swatchX - 4f - boxX,
                getPrimarySettingColor(alpha),
                mouseX,
                mouseY,
                state,
                getSettingTextKey(colorSetting)
        );

        int argb = colorSetting.getColorRgb();
        int preview = ColorUtils.rgba((argb >> 16) & 255, (argb >> 8) & 255, argb & 255,
                Math.round(alpha * colorSetting.getAlphaValue()));
        RenderUtils.drawRoundedRect(context.getMatrices(), swatchX, swatchY, swatchW, swatchH, 3f, preview);
        RenderUtils.drawRoundedRectOutline(context.getMatrices(), swatchX, swatchY, swatchW, swatchH, 3f, 3f, 3f, 3f, 0.6f,
                ColorUtils.setAlphaColor(colorTheme, Math.round(alpha * 0.6f)));

        float openProgress = ClickGuiLayout.expansion(colorSetting);
        if (openProgress <= 0.01f) {
            return;
        }
        int panelAlpha = (int) (alpha * openProgress);
        float paletteX = boxX;
        float paletteW = rowW;
        float paletteY = settingY + ClickGuiLayout.COLOR_HEADER_HEIGHT;
        float paletteH = ClickGuiLayout.COLOR_PALETTE_HEIGHT * openProgress;
        float hue = colorSetting.getHue();
        int hueRgb = java.awt.Color.getHSBColor(hue, 1f, 1f).getRGB();
        int hueOpaque = ColorUtils.rgba((hueRgb >> 16) & 255, (hueRgb >> 8) & 255, hueRgb & 255, panelAlpha);
        int whiteOpaque = ColorUtils.rgba(255, 255, 255, panelAlpha);
        int blackTransparent = ColorUtils.rgba(0, 0, 0, 0);
        int blackOpaque = ColorUtils.rgba(0, 0, 0, panelAlpha);

        ScissorUtils.push();
        ScissorUtils.setFromComponentCoordinates(panelX + ClickGuiLayout.MODULE_PADDING, settingY - 2,
                ClickGuiLayout.MODULE_INNER_WIDTH, ClickGuiLayout.calculateColorSettingHeight(colorSetting));
        // Saturation/brightness palette: white -> hue horizontally, transparent -> black vertically.
        RenderUtils.drawGradientRect(context.getMatrices(), paletteX, paletteY, paletteW, paletteH, 3f, whiteOpaque, hueOpaque, true);
        RenderUtils.drawGradientRect(context.getMatrices(), paletteX, paletteY, paletteW, paletteH, 3f,
                blackTransparent, blackTransparent, blackOpaque, blackOpaque);
        float cursorX = paletteX + colorSetting.getSaturation() * paletteW;
        float cursorY = paletteY + (1f - colorSetting.getBrightness()) * paletteH;
        RenderUtils.drawRoundCircle(context.getMatrices(), cursorX, cursorY, 4.5f, ColorUtils.rgba(255, 255, 255, panelAlpha));
        RenderUtils.drawRoundCircle(context.getMatrices(), cursorX, cursorY, 3f, preview);

        float hueY = paletteY + ClickGuiLayout.COLOR_PALETTE_HEIGHT * openProgress + ClickGuiLayout.COLOR_PANEL_GAP;
        float barH = ClickGuiLayout.COLOR_BAR_HEIGHT;
        // Hue bar: six spectrum segments.
        float segW = paletteW / 6f;
        for (int i = 0; i < 6; i++) {
            int c0 = java.awt.Color.getHSBColor(i / 6f, 1f, 1f).getRGB();
            int c1 = java.awt.Color.getHSBColor((i + 1) / 6f, 1f, 1f).getRGB();
            RenderUtils.drawGradientRect(context.getMatrices(), paletteX + i * segW, hueY, segW + 0.5f, barH, 1f,
                    ColorUtils.rgba((c0 >> 16) & 255, (c0 >> 8) & 255, c0 & 255, panelAlpha),
                    ColorUtils.rgba((c1 >> 16) & 255, (c1 >> 8) & 255, c1 & 255, panelAlpha), true);
        }
        float hueCursorX = paletteX + hue * paletteW;
        RenderUtils.drawRoundCircle(context.getMatrices(), hueCursorX, hueY + barH / 2f, 5f, ColorUtils.rgba(255, 255, 255, panelAlpha));
        RenderUtils.drawRoundCircle(context.getMatrices(), hueCursorX, hueY + barH / 2f, 3f, preview);

        // Alpha bar: transparent -> full color.
        float alphaY = hueY + barH + 3f;
        int full = ColorUtils.rgba((argb >> 16) & 255, (argb >> 8) & 255, argb & 255, panelAlpha);
        int transparent = ColorUtils.rgba((argb >> 16) & 255, (argb >> 8) & 255, argb & 255, 0);
        RenderUtils.drawGradientRect(context.getMatrices(), paletteX, alphaY, paletteW, barH, 1f, transparent, full, true);
        float alphaCursorX = paletteX + colorSetting.getAlphaValue() * paletteW;
        RenderUtils.drawRoundCircle(context.getMatrices(), alphaCursorX, alphaY + barH / 2f, 5f, ColorUtils.rgba(255, 255, 255, panelAlpha));
        RenderUtils.drawRoundCircle(context.getMatrices(), alphaCursorX, alphaY + barH / 2f, 3f, preview);
        ScissorUtils.pop();
    }

    private void renderBindSetting(WContext context, float panelX, float settingY, int alpha, int colorTheme, double mouseX, double mouseY, BindSetting bindSetting, ClickGuiState state) {
        boolean binding = state.getBindingSetting() == bindSetting;
        AnimationUtils bindAnimation = state.getBindAnimation(getBindKey(bindSetting), binding);
        bindAnimation.update(binding ? 1f : 0f);
        float progress = bindAnimation.getValue();

        String bindString = binding ? "..." : state.toEnglish(KeyBoardUtils.getBindName(bindSetting.getKey()));
        float bindTextWidth = issue(12).getWidth(bindString);
        float bindWidth = Math.max(22f, bindTextWidth + 9f);
        float bindX = panelX + ClickGuiLayout.SETTING_RIGHT - bindWidth;
        float bindY = settingY - 1.5f;
        float bindH = 12f;

        int bindBackgroundColor = ColorUtils.setAlphaColor(
                ColorUtils.interpolateColor(ColorUtils.darken(colorTheme, 0.15f), colorTheme, progress),
                alpha
        );
        int bindTextColor = ColorUtils.setAlphaColor(ColorUtils.interpolateColor(ColorUtils.rgb(140, 139, 145), -1, progress), alpha);

        RenderUtils.drawRoundedRect(context.getMatrices(), bindX, bindY, bindWidth, bindH, 3.5f, bindBackgroundColor);
        // Labelling centred on both axes (same -2.3px glyph-centre calibration as action buttons).
        issue(12).drawCenteredString(context.getMatrices(), bindString, bindX + bindWidth * 0.5f,
                bindY + bindH * 0.5f - 2.3f, bindTextColor);
        drawStringWithHoverScroll(
                issue(12),
                context.getMatrices(),
                Lang.tr(bindSetting.name()),
                panelX + ClickGuiLayout.SETTING_LEFT,
                settingY + 1,
                (bindX - 4f) - (panelX + ClickGuiLayout.SETTING_LEFT),
                getPrimarySettingColor(alpha),
                mouseX,
                mouseY,
                state,
                getSettingTextKey(bindSetting)
        );
    }

    private String getModeKey(ModeSetting setting, String mode) {
        return System.identityHashCode(setting) + "_mode_" + mode;
    }

    private String getListKey(ListSetting setting, BooleanSetting entry) {
        return setting.hashCode() + "_list_" + entry.name();
    }

    private String getBindKey(BindSetting setting) {
        return setting.hashCode() + "_bind";
    }

    private String formatSliderValue(FloatSetting setting) {
        float value = setting.get();
        float increment = setting.getIncrement();
        if (increment >= 1f) {
            return String.valueOf((int) value);
        }
        if (increment >= 0.1f) {
            return String.format("%.1f", value);
        }
        return String.format("%.2f", value);
    }

    private void drawStringWithHoverScroll(Font font, MatrixStack matrix, String text, float x, float y, float maxWidth, int color, double mouseX, double mouseY, ClickGuiState state, String animationKey) {
        if (text == null || text.isEmpty() || maxWidth <= 0f) {
            return;
        }

        // Static fit: truncate with an ellipsis instead of marquee-scrolling,
        // so labels never slide under neighbouring controls.
        String shown = text;
        if (font.getWidth(shown) > maxWidth) {
            while (shown.length() > 1 && font.getWidth(shown + "…") > maxWidth) {
                shown = shown.substring(0, shown.length() - 1);
            }
            shown = shown + "…";
        }
        font.draw(matrix, shown, x, y, color);
    }

    private int getPrimarySettingColor(int alpha) {
        return ColorUtils.rgba(245, 245, 248, alpha);
    }

    private int getSecondarySettingColor(int alpha) {
        return ColorUtils.rgba(186, 186, 194, alpha);
    }

    private boolean isTextHovered(float x, float y, float width, float height, double mouseX, double mouseY) {
        return mouseX >= x && mouseX <= x + width && mouseY >= y - 2.0f && mouseY <= y + height + 2.0f;
    }

    private float getHoverScrollOffset(float maxOffset, float phase) {
        if (maxOffset <= 0.0f) {
            return 0.0f;
        }

        float pingPong = phase < 0.5f ? (phase * 2.0f) : (2.0f - phase * 2.0f);
        float eased = pingPong * pingPong * (3.0f - 2.0f * pingPong);
        return maxOffset * eased;
    }

    private String getSettingTextKey(Setting setting) {
        return "setting_text_" + System.identityHashCode(setting);
    }

    private Font issue(int size) {
        return Fonts.getFont("suisse", size);
    }
}
