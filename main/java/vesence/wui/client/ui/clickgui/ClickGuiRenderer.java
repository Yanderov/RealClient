package vesence.wui.client.ui.clickgui;

import vesence.utils.lang.Lang;
import vesence.wui.api.utils.render.WContext;
import net.minecraft.client.util.Window;
import net.minecraft.util.math.MathHelper;
import vesence.wui.Wonderful;
import vesence.wui.api.utils.color.ColorUtils;
import vesence.wui.api.utils.input.KeyBoardUtils;
import vesence.wui.api.utils.math.HoveringUtils;
import vesence.wui.api.utils.render.RenderUtils;
import vesence.wui.api.utils.render.fonts.msdf.Font;
import vesence.wui.api.utils.render.fonts.msdf.Fonts;
import vesence.wui.api.utils.scissor.ScissorUtils;
import vesence.wui.client.modules.Module;
import vesence.wui.client.modules.settings.Setting;

import java.util.ArrayList;
import java.util.List;

public class ClickGuiRenderer {
    private final ClickGuiState state;
    private final ClickGuiSettingRenderer settingRenderer;
    private final ClickGuiThemeSelector themeSelector;

    public ClickGuiRenderer(ClickGuiState state, ClickGuiSettingRenderer settingRenderer, ClickGuiThemeSelector themeSelector) {
        this.state = state;
        this.settingRenderer = settingRenderer;
        this.themeSelector = themeSelector;
    }

    /** Fade of the GUI open animation, applied to the HUD-style surfaces. */
    private float alphaMul = 1f;

    public void render(WContext context, int mouseX, int mouseY, Window window, float animationProgress) {
        if (window == null) {
            return;
        }

        float alphaMul = MathHelper.clamp(animationProgress, 0.0f, 1.0f);
        int shadeColor = getFadeShadeColor(alphaMul, 120);
        int colorTheme = getThemeColor();
        Module hoveredModule = null;

        this.alphaMul = alphaMul;
        Module.ModuleCategory[] categories = Module.ModuleCategory.values();
        for (int i = 0; i < categories.length; i++) {
            Module.ModuleCategory category = categories[i];
            float panelX = ClickGuiLayout.getCategoryPanelX(state.getX(), i);
            Module categoryHoveredModule = renderCategoryPanel(context, mouseX, mouseY, panelX, category, colorTheme, alphaMul, shadeColor);
            if (categoryHoveredModule != null) {
                hoveredModule = categoryHoveredModule;
            }
        }

        renderSearch(context, categories.length, colorTheme, alphaMul, getFadeShadeColor(alphaMul, 95));
        themeSelector.render(context, window, state.getRenderOffsetY(), alphaMul, getFadeShadeColor(alphaMul, 95));
        // No module descriptions on hover: short labels only, nothing wall-of-text to read.
    }

    private Module renderCategoryPanel(WContext context, int mouseX, int mouseY, float panelX, Module.ModuleCategory category, int colorTheme, float alphaMul, int shadeColor) {
        float panelY = state.getY() + state.getRenderOffsetY();
        GuiSurface.panel(context.getMatrices(), panelX, panelY, ClickGuiLayout.WIDTH, ClickGuiLayout.HEIGHT, 8, GuiSurface.PANEL_ALPHA, alphaMul, true);
        RenderUtils.drawRoundedRect(context.getMatrices(), panelX + 6, panelY + 23, ClickGuiLayout.WIDTH - 12, 0.5F, 0, ColorUtils.rgba(255, 255, 255, (int) (18 * alphaMul)));

        icons(14).drawCenteredString(context.getMatrices(), category.getIcons(), panelX + 55 - (issue(15).getWidth(category.getName()) / 2F) - 4, panelY + 10, alpha(colorTheme, alphaMul));
        issue(15).drawCenteredString(context.getMatrices(), category.getName(), panelX + 57, panelY + 9, alpha(-1, alphaMul));

        float contentY = ClickGuiLayout.getContentY(panelY);
        float contentHeight = ClickGuiLayout.getContentHeight();
        state.clampScroll(category, contentHeight);
        float moduleY = contentY + state.getScroll(category);
        Module hoveredModule = null;

        ScissorUtils.push();
        ScissorUtils.setFromComponentCoordinates(panelX, contentY, ClickGuiLayout.WIDTH, contentHeight);

        for (Module module : state.getModules(category)) {
            float openProgress = state.getOpenProgress(module);
            float moduleHeight = ClickGuiLayout.getModuleHeight(module, openProgress);

            if (moduleY + moduleHeight + ClickGuiLayout.MODULE_GAP >= contentY && moduleY <= contentY + contentHeight) {
                Module moduleHover = renderModule(context, mouseX, mouseY, panelX, moduleY, module, openProgress, moduleHeight, colorTheme, alphaMul, shadeColor);
                if (moduleHover != null) {
                    hoveredModule = moduleHover;
                }
            }

            moduleY += ClickGuiLayout.MODULE_GAP + moduleHeight;
        }

        ScissorUtils.pop();
        return hoveredModule;
    }

    private Module renderModule(WContext context, int mouseX, int mouseY, float panelX, float moduleY, Module module, float openProgress, float moduleHeight, int colorTheme, float alphaMul, int shadeColor) {
        List<Setting> settings = module.getSettings();
        float enableProgress = state.getEnableProgress(module);
        renderModuleBackground(context, panelX, moduleY, moduleHeight, enableProgress, colorTheme, shadeColor);

        String moduleName = Lang.tr(module.getName());
        String bindText = "";
        if (state.getBindingModule() == module) {
            bindText = " [...]";
        } else if (module.getKey() != -1) {
            bindText = " [" + state.toEnglish(KeyBoardUtils.getBindName(module.getKey())) + "]";
        }

        int nameColor = alpha(ColorUtils.interpolateColor(ColorUtils.rgba(255, 255, 255, 105), -1, enableProgress), alphaMul);
        int bindColor = alpha(ColorUtils.interpolateColor(ColorUtils.rgba(255, 255, 255, 65), ColorUtils.rgba(255, 255, 255, 150), enableProgress), alphaMul);

        // Glowing enable dot before the module name: makes on/off readable at a glance
        // in every theme (in the black & white theme it stays contrasting via dotCore).
        if (enableProgress > 0.02f) {
            float dotX = panelX + ClickGuiLayout.SETTING_LEFT - 5.0f;
            float dotY = moduleY + 10.0f;
            int core = GuiSurface.dotCore(colorTheme);
            int glow = ColorUtils.setAlphaColor(core, Math.round(255f * 0.32f * enableProgress * alphaMul));
            RenderUtils.drawRoundCircle(context.getMatrices(), dotX, dotY, 13.0f * enableProgress, glow);
            int coreColored = ColorUtils.setAlphaColor(core, Math.round(255f * enableProgress * alphaMul));
            RenderUtils.drawRoundCircle(context.getMatrices(), dotX, dotY, 2.6f + 2.2f * enableProgress, coreColored);
        }

        // Name (+ bind) must stay left of the settings dots; a too long name slides instead of overlapping them.
        float rowMax = (panelX + 92f) - (panelX + ClickGuiLayout.SETTING_LEFT);
        float bindWidth = bindText.isEmpty() ? 0f : issue(11).getWidth(bindText);
        float nameMax = Math.max(20f, rowMax - bindWidth);
        float nameWidth = Math.min(issue(14).getWidth(moduleName), nameMax);
        Marquee.draw(issue(14), context.getMatrices(), moduleName, panelX + ClickGuiLayout.SETTING_LEFT, moduleY + 8, nameMax, nameColor);
        if (!bindText.isEmpty()) {
            Marquee.draw(issue(11), context.getMatrices(), bindText, panelX + ClickGuiLayout.SETTING_LEFT + nameWidth, moduleY + 9,
                    rowMax - nameWidth, bindColor);
        }

        if (settings != null && !settings.isEmpty() && ClickGuiLayout.hasVisibleSettings(settings)) {
            renderModuleDots(context, panelX, moduleY, module, enableProgress, alphaMul);
        }

        if (settings != null && !settings.isEmpty()) {
            settingRenderer.render(context, module, panelX, moduleY, openProgress, colorTheme, mouseX, mouseY, state);
        }

        if (HoveringUtils.isHovered(mouseX, mouseY, panelX + ClickGuiLayout.MODULE_PADDING, moduleY, ClickGuiLayout.MODULE_INNER_WIDTH, moduleHeight)) {
            return module;
        }
        return null;
    }

    private void renderModuleBackground(WContext context, float panelX, float moduleY, float moduleHeight, float enableProgress, int colorTheme, int shadeColor) {
        // Same pill tint as HUD rows; an enabled module is a denser pill (like a HUD header).
        // The density follows the enable animation so toggling modules animates smoothly.
        int pillAlpha = Math.round(GuiSurface.ROW_ALPHA + (GuiSurface.ROW_ON_ALPHA - GuiSurface.ROW_ALPHA) * enableProgress);
        GuiSurface.panel(context.getMatrices(), panelX + ClickGuiLayout.MODULE_PADDING, moduleY - 0.5f,
                ClickGuiLayout.MODULE_INNER_WIDTH, moduleHeight + 1, 5,
                pillAlpha, alphaMul, false);
    }

    private void renderModuleDots(WContext context, float panelX, float moduleY, Module module, float enableProgress, float alphaMul) {
        int dotsColor = alpha(ColorUtils.interpolateColor(ColorUtils.rgba(255, 255, 255, 100), ColorUtils.rgba(255, 255, 255, 220), enableProgress), alphaMul);
        float dotsX = panelX + 97.5f;
        float baseY = moduleY + 10f;
        float spacing = 2f;
        float radius = 2.1f;
        float bottomXOffset = 2.1f;
        float angle = state.updateDotsRotation(module, module.isOpen() ? (float) (Math.PI / 2f) : 0f);
        float cos = (float) Math.cos(angle);
        float sin = (float) Math.sin(angle);
        float[][] offsets = {
                {0f, -spacing},
                {-bottomXOffset, spacing},
                {bottomXOffset, spacing}
        };

        for (float[] offset : offsets) {
            float rx = offset[0] * cos - offset[1] * sin;
            float ry = offset[0] * sin + offset[1] * cos;
            RenderUtils.drawRoundCircle(context.getMatrices(), dotsX + rx, baseY + ry, radius, dotsColor);
        }
    }

    private int getThemeColor() {
        if (!Wonderful.INSTANCE.themeStorage.getThemes().getTheme().getName().equals("Rainbow")) {
            return Wonderful.INSTANCE.themeStorage.getThemes().getTheme().color[0];
        }
        return ColorUtils.getThemeColor();
    }

    private void renderSearch(WContext context, int categoryCount, int colorTheme, float alphaMul, int shadeColor) {
        float searchY = ClickGuiLayout.getSearchY(state.getY() + state.getRenderOffsetY());
        float searchW = getSearchWidth();
        float searchX = ClickGuiLayout.getSearchX(state.getX(), categoryCount, searchW);
        float searchH = ClickGuiLayout.SEARCH_HEIGHT;
        float selectionPaddingLeft = 3.0f;
        float selectionPaddingRight = 1.5f;
        int borderColor = ColorUtils.darken(colorTheme, 0.12f);

        GuiSurface.panel(context.getMatrices(), searchX, searchY, searchW, searchH, 5f, GuiSurface.PANEL_ALPHA, alphaMul, true);

        String query = state.getSearchText();
        String text = query.isEmpty() ? "Search..." : query;
        int textColor = query.isEmpty()
                ? alpha(ColorUtils.rgba(255, 255, 255, 110), alphaMul)
                : alpha(ColorUtils.rgba(255, 255, 255, 230), alphaMul);

        float iconX = searchX + ClickGuiLayout.SEARCH_ICON_X;
        float textX = searchX + ClickGuiLayout.SEARCH_TEXT_X;
        float textY = searchY + 6.2f;
        iconsNew(18).drawGradientStringHorizontal(context.getMatrices(), "l", iconX + 2, searchY + 6.5f, alpha(colorTheme, alphaMul), alpha(colorTheme, alphaMul));

        ScissorUtils.push();
        ScissorUtils.setFromComponentCoordinates(
                textX - selectionPaddingLeft,
                searchY,
                searchW - ClickGuiLayout.SEARCH_TEXT_X - ClickGuiLayout.SEARCH_RIGHT_PADDING + selectionPaddingLeft,
                searchH
        );
        if (!query.isEmpty() && state.hasSearchSelection()) {
            int selectionStart = state.getSearchSelectionStart();
            int selectionEnd = state.getSearchSelectionEnd();
            float selectedX = textX + issue(14).getWidth(query.substring(0, selectionStart)) - selectionPaddingLeft;
            float selectedW = issue(14).getWidth(query.substring(selectionStart, selectionEnd)) + selectionPaddingLeft + selectionPaddingRight;
            RenderUtils.drawRoundedRect(context.getMatrices(), selectedX, searchY + 3.8f, selectedW, 10.5f, 1.5f, alpha(ColorUtils.rgba(42, 115, 255, 155), alphaMul));
        }

        issue(14).draw(context.getMatrices(), text, textX, textY + 1, textColor);
        if (state.isSearchActive() && (System.currentTimeMillis() / 500L) % 2L == 0L) {
            float cursorX = textX + issue(14).getWidth(query.substring(0, Math.min(state.getSearchCursor(), query.length())));
            RenderUtils.drawRoundedRect(context.getMatrices(), cursorX + 1f, searchY + 4.5f, 0.8f, 9f, 0f, alpha(ColorUtils.applyAlpha(colorTheme, 0.9f), alphaMul));
        }
        ScissorUtils.pop();
    }

    private float getSearchWidth() {
        String query = state.getSearchText();
        String text = query.isEmpty() ? "Search..." : query;
        float contentWidth = ClickGuiLayout.SEARCH_TEXT_X + issue(14).getWidth(text) + ClickGuiLayout.SEARCH_RIGHT_PADDING;
        return Math.max(ClickGuiLayout.SEARCH_WIDTH, contentWidth);
    }

    private Font issue(int size) {
        return Fonts.getFont("suisse", size);
    }

    private Font icons(int size) {
        return Fonts.getFont("icon", size);
    }

    private Font iconsNew(int size) {
        return Fonts.getFont("icon1", size);
    }

    private int alpha(int color, float alphaMul) {
        return ColorUtils.applyAlpha(color, alphaMul);
    }

    private int getFadeShadeColor(float alphaMul, int maxAlpha) {
        int alpha = MathHelper.clamp((int) ((1.0f - alphaMul) * maxAlpha), 0, 255);
        return ColorUtils.rgba(0, 0, 0, alpha);
    }
}
