package vesence.ui.clickgui.compact;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import vesence.Vesence;
import vesence.module.api.Category;
import vesence.module.api.Module;
import vesence.module.api.setting.Setting;
import vesence.module.api.setting.impl.HueSetting;
import vesence.module.impl.misc.ClickGui;
import vesence.renderengine.render.Renderer2D;
import vesence.ui.clickgui.GuiScreen;
import vesence.ui.clickgui.compact.setting.CompactGuiMouseClickedSetting;
import vesence.ui.clickgui.compact.setting.CompactGuiRenderSetting;
import vesence.ui.clickgui.component.render.ClickRippleEffect;
import vesence.ui.clickgui.component.render.GuiRenderModePopup;
import vesence.ui.clickgui.setup.AppearanceSetupOverlay;
import vesence.utils.render.math.animation.anim.util.Easings;
import vesence.utils.render.text.FontRegistry;
import vesence.utils.render.utils.ClipboardUtil;
import vesence.utils.render.utils.KeyUtil;

import org.lwjgl.glfw.GLFW;

import java.util.List;

@Environment(EnvType.CLIENT)
public class CompactGuiClick {

    private static final float NAV_DRAG_HANDLE_W = 19.0f;

    public static float[] findColorPickerPosition(Renderer2D renderer2D, HueSetting hueSetting) {
        if (hueSetting == null) {
            return null;
        } else {
            int index = 1;
            float downY = GuiScreen.getScrollUtil().getScroll();
            float downYSetting1 = 0.0F;
            float downYSetting2 = 0.0F;

            for (Module module : GuiScreen.modules) {
                float settingsHeight = 12.0F;
                if (GuiScreen.openSettingsModules.contains(module)) {
                    for (Setting setting : module.getSettingsForGUI()) {
                        settingsHeight += CompactGuiRenderSetting.getSettingHeight(
                                renderer2D, setting) + setting.getLayoutGap(3.5F);
                    }

                    settingsHeight = Math.max(settingsHeight, 20.0F);
                }

                if (index % 2 == 0) {
                    float currentDownY = downY + downYSetting2 - 30.0F;
                    if (GuiScreen.openSettingsModules.contains(module)) {
                        float settingY = GuiScreen.y + 64.69F + currentDownY + 4.0F;
                        float settingX = GuiScreen.x + 238.35F + 9.0F;
                        float settingWidth = 111.47F;
                        float totalSettingsHeight = 0.0F;

                        for (Setting setting : module.getSettingsForGUI()) {
                            if (setting == hueSetting) {
                                float pickerX = settingX + settingWidth - 15.0F;
                                float pickerY = settingY + totalSettingsHeight - 5.0F;
                                return new float[]{pickerX, pickerY};
                            }

                            totalSettingsHeight += CompactGuiRenderSetting.getSettingHeight(
                                    renderer2D, setting) + setting.getLayoutGap(3.5F);
                        }

                        downYSetting2 += settingsHeight;
                    }
                } else {
                    float currentDownY = downY + downYSetting1;
                    if (GuiScreen.openSettingsModules.contains(module)) {
                        float settingY = GuiScreen.y + 64.69F + currentDownY + 4.0F;
                        float settingX = GuiScreen.x + 111.885F + 9.0F;
                        float settingWidth = 111.47F;
                        float totalSettingsHeight = 0.0F;

                        for (Setting setting : module.getSettingsForGUI()) {
                            if (setting == hueSetting) {
                                float pickerX = settingX + settingWidth - 15.0F;
                                float pickerY = settingY + totalSettingsHeight - 5.0F;
                                return new float[]{pickerX, pickerY};
                            }

                            totalSettingsHeight += CompactGuiRenderSetting.getSettingHeight(
                                    renderer2D, setting) + setting.getLayoutGap(3.5F);
                        }

                        downYSetting1 += settingsHeight;
                    }

                    downY += 30.325F;
                }

                index++;
            }

            return null;
        }
    }
    public static boolean mouseClicked(Renderer2D renderer, int rawMouseX, int rawMouseY, int button) {
        if (button == 0 && CompactGuiRender.isSetupButtonHovered(rawMouseX, rawMouseY)) {
            CompactGuiScreen.searchActive = false;
            CompactGuiScreen.searchText = "";
            AppearanceSetupOverlay.reopen();
            vesence.utils.render.utils.SoundUtil.playUi("switchcategory", 0.2F);
            return true;
        }

        int mouseX = (int) CompactGuiScreen.toGuiX(rawMouseX, rawMouseY);
        int mouseY = (int) CompactGuiScreen.toGuiY(rawMouseY);

        if (button == 0 && isLeftResizeBorderHovered(mouseX, mouseY)) {
            if (CompactGuiScreen.isWidthResizeLocked()) {
                CompactGuiScreen.beginBlockedWidthResize();
            } else {
                CompactGuiScreen.beginWidthResize(rawMouseX);
            }
            return true;
        }

        if (CompactGuiScreen.searchActive && !isSearchFieldHovered(mouseX, mouseY)) {
            CompactGuiScreen.searchActive = false;
            CompactGuiScreen.searchSelectAll = false;
        }

        if (CompactViewSwitcher.handleSwitcherClick(mouseX, mouseY, button)) {
            vesence.utils.render.utils.SoundUtil.playUi("switchcategory", 0.2F);
            return true;
        }

        CompactGuiScreen.searchSelectAll = false;
        GuiScreen.textSelectAll = false;

        if (GuiScreen.activeModuleBind != null && button >= 0) {
            Module module = GuiScreen.activeModuleBind;
            if (!module.supportsBinds()) {
                module.bind = -1;
                module.binding = false;
                GuiScreen.activeModuleBind = null;
                return true;
            }
            module.bind = -100 - button;
            module.binding = false;
            GuiScreen.getModuleBindAnimation(module).run(1.0, 0.2, Easings.SINE_OUT);
            GuiScreen.activeModuleBind = null;
            if (Vesence.get.configManager != null) Vesence.get.configManager.autoSave();
            return true;
        }

        if (GuiScreen.activeBindSetting != null && button >= 0) {
            GuiScreen.activeBindSetting.key = GuiScreen.activeBindSetting instanceof vesence.module.impl.delta.assistant.DeltaBindSetting
                    ? vesence.module.impl.delta.assistant.DeltaBindSetting.mouseCode(button)
                    : -100 - button;
            GuiScreen.activeBindSetting.active = false;
            GuiScreen.activeBindSetting = null;
            if (Vesence.get.configManager != null) Vesence.get.configManager.autoSave();
            return true;
        }

        if (GuiScreen.activeModeSetting != null && GuiScreen.activeModeSetting.opened) {
            if ((button == 0 || button == 1) && GuiRenderModePopup.isHovered(mouseX, mouseY)) {
                String hoveredMode = GuiRenderModePopup.getHoveredMode(mouseX, mouseY);
                if (hoveredMode != null) {
                    if (button == 1) {
                        GuiScreen.activeModeSetting.toggleFavorite(hoveredMode);
                    } else {
                        GuiScreen.activeModeSetting.currentMode = hoveredMode;
                        GuiScreen.activeModeSetting.index = GuiScreen.activeModeSetting.modes.indexOf(hoveredMode);
                        GuiScreen.activeModeSetting.opened = false;
                        if (vesence.module.impl.visuals.Ambience.isSkyModeSetting(GuiScreen.activeModeSetting)) {
                            vesence.module.impl.visuals.Ambience.previewSkyMode(null);
                        }
                    }
                    if (Vesence.get.configManager != null) Vesence.get.configManager.autoSave();
                    if (button == 0) GuiScreen.activeModeSetting = null;
                    return true;
                }
            }
            GuiScreen.activeModeSetting.opened = false;
            GuiScreen.activeModeSetting = null;
            return true;
        }

        float gx = CompactGuiScreen.x;
        float gy = CompactGuiScreen.y;
        float gw = CompactGuiScreen.GUI_W;
        float gh = CompactGuiScreen.GUI_H;

        if (CompactModuleWindow.handleClick(mouseX, mouseY, button)) return true;

        if (!CompactGuiRender.isHovered(mouseX, mouseY, gx, gy, gw, gh)) return false;

        if (GuiScreen.editingSliderSetting != null) {
            vesence.module.api.setting.impl.SliderSetting prevEdit = GuiScreen.editingSliderSetting;
            vesence.ui.clickgui.compact.setting.CompactGuiMouseClickedSetting.commitSliderEdit(prevEdit);
        }

        float lpx = gx + CompactGuiScreen.LEFT_PANEL_GAP;
        float lpy = gy + CompactGuiScreen.LEFT_PANEL_GAP + 25;
        float lpw = CompactGuiScreen.LEFT_PANEL_W + 5f;
        float lph = gh - CompactGuiScreen.LEFT_PANEL_GAP * 2;

        if (CompactGuiRender.isHovered(mouseX, mouseY, lpx, lpy, lpw, lph)) {
            return handleLeftPanelClick(renderer, mouseX, mouseY, button, lpx, lpy, lpw, lph);
        }

        float rpx = gx + CompactGuiScreen.LEFT_PANEL_W + CompactGuiScreen.LEFT_PANEL_GAP * 2;
        float rpy = gy + CompactGuiScreen.LEFT_PANEL_GAP;
        float rpw = CompactGuiScreen.RIGHT_PANEL_W;
        float rph = gh - CompactGuiScreen.LEFT_PANEL_GAP * 2;

        if (CompactGuiRender.isHovered(mouseX, mouseY, rpx, rpy, rpw, rph)) {
            return handleRightPanelClick(renderer, mouseX, mouseY, button, rpx, rpy, rpw, rph);
        }

        return false;
    }

    private static boolean isSearchFieldHovered(int mouseX, int mouseY) {
        float panelX = CompactGuiScreen.x + CompactGuiScreen.LEFT_PANEL_GAP;
        float panelY = CompactGuiScreen.y + CompactGuiScreen.LEFT_PANEL_GAP + 25;
        float searchX = panelX + CompactGuiScreen.LEFT_PADDING;
        float searchY = panelY + CompactGuiScreen.LEFT_PADDING - 7;
        return CompactGuiRender.isHovered(
                mouseX, mouseY, searchX, searchY,
                CompactGuiScreen.SEARCH_W, CompactGuiScreen.LEFT_SEARCH_H);
    }

    private static boolean isLeftResizeBorderHovered(float mouseX, float mouseY) {
        float centerY = CompactGuiScreen.y + CompactGuiScreen.GUI_H * 0.5f;
        boolean overHandle = mouseX >= CompactGuiScreen.x - 13.0f
                && mouseX <= CompactGuiScreen.x
                && mouseY >= centerY - 18.0f
                && mouseY <= centerY + 18.0f;
        boolean overEdge = mouseX >= CompactGuiScreen.x - 5.0f
                && mouseX <= CompactGuiScreen.x + 5.0f
                && mouseY >= CompactGuiScreen.y + 5.0f
                && mouseY <= CompactGuiScreen.y + CompactGuiScreen.GUI_H - 5.0f;
        return overHandle || overEdge;
    }

    private static boolean handleLeftPanelClick(Renderer2D renderer, int mouseX, int mouseY, int button,
                                                 float panelX, float panelY, float panelW, float panelH) {
        float sx = panelX + CompactGuiScreen.LEFT_PADDING;
        float sy = panelY + CompactGuiScreen.LEFT_PADDING;
        float sw = CompactGuiScreen.SEARCH_W;

        if (button == 1) return false;

        if (CompactGuiRender.isHovered(mouseX, mouseY, sx, sy - 7, sw, CompactGuiScreen.LEFT_SEARCH_H)) {
            CompactGuiScreen.selectMainView(CompactGuiScreen.MainView.MODULES);
            CompactGuiScreen.searchActive = !CompactGuiScreen.searchActive;
            return true;
        }

        float catStartY = sy + CompactGuiScreen.LEFT_SEARCH_H + CompactGuiScreen.LEFT_SEARCH_SECTION_GAP;
        for (Category category : CompactGuiScreen.getMainCategoryOrder()) {
            float cy = catStartY + CompactGuiScreen.getRenderedCategoryYOffset(category);
            if (CompactGuiRender.isHovered(mouseX, mouseY, sx, cy, sw, CompactGuiScreen.LEFT_CATEGORY_H)) {
                if (button == 0 && isNavigationDragHandle(mouseX, mouseY, sx, cy, sw)) {
                    CompactGuiScreen.beginCategoryNavDrag(category, mouseY - catStartY);
                    return true;
                }
                boolean changed = !CompactGuiScreen.isCategoryVisuallySelected(category);
                CompactGuiScreen.selectMainView(CompactGuiScreen.MainView.MODULES);
                CompactGuiScreen.searchActive = false;
                CompactGuiScreen.searchText = "";
                CompactGuiScreen.selectCategory(category);
                if (changed) vesence.utils.render.utils.SoundUtil.playUi("switchcategory", 0.2F);
                return true;
            }
        }

        for (CompactGuiScreen.SidebarTab tab : CompactGuiScreen.SidebarTab.values()) {
            float cy = catStartY + CompactGuiScreen.getRenderedSidebarYOffset(tab);
            if (!CompactGuiRender.isHovered(
                    mouseX, mouseY, sx, cy, sw,
                    CompactGuiScreen.LEFT_CATEGORY_H)) {
                continue;
            }
            boolean changed = !CompactGuiScreen.isSidebarTabVisuallySelected(tab);
            CompactGuiScreen.selectSidebarTab(tab);
            if (changed) {
                vesence.utils.render.utils.SoundUtil.playUi(
                        "switchcategory", 0.2F);
            }
            return true;
        }

        CompactGuiScreen.searchActive = false;
        return true;
    }

    private static boolean isNavigationDragHandle(int mouseX, int mouseY, float x, float y, float width) {
        return CompactGuiRender.isHovered(mouseX, mouseY, x + width - NAV_DRAG_HANDLE_W, y,
                NAV_DRAG_HANDLE_W, CompactGuiScreen.LEFT_CATEGORY_H);
    }

    public static boolean mouseDragged(double rawMouseX, double rawMouseY, int button) {
        if (button == 0 && CompactGuiScreen.updateWidthResize(rawMouseX)) {
            return true;
        }
        float mouseX = CompactGuiScreen.toGuiX(rawMouseX, rawMouseY);
        float mouseY = CompactGuiScreen.toGuiY(rawMouseY);
        if (button != 0 || !CompactGuiScreen.isNavigationDragging()) return false;
        float panelY = CompactGuiScreen.y + CompactGuiScreen.LEFT_PANEL_GAP + 25;
        float searchY = panelY + CompactGuiScreen.LEFT_PADDING;
        float catStartY = searchY + CompactGuiScreen.LEFT_SEARCH_H + CompactGuiScreen.LEFT_SEARCH_SECTION_GAP;
        CompactGuiScreen.updateNavigationDrag(mouseY - catStartY);
        return true;
    }

    public static boolean mouseReleased() {
        boolean widthResizeReleased = CompactGuiScreen.endWidthResize();

        return CompactGuiScreen.endNavigationDrag() || widthResizeReleased;
    }

    private static boolean handleRightPanelClick(Renderer2D renderer, int mouseX, int mouseY, int button,
                                                  float panelX, float panelY, float panelW, float panelH) {
        if (button != 0 && button != 1) return false;
        if (CompactGuiScreen.isSidebarPlaceholderContentSelected()
                && CompactGuiScreen.searchText.isEmpty()) {
            return true;
        }

        if (CompactGuiScreen.themeSelected && CompactGuiScreen.searchText.isEmpty()) {
            if (button != 0) return false;
            float cXt = CompactGuiRender.getThemeContentX(panelX);
            float cYt = CompactGuiRender.getThemeContentY(panelY);
            float cWt = CompactGuiRender.getThemeContentWidth(panelW);
            float scrollOffT = CompactGuiScreen.moduleScroll.getScroll();
            vesence.module.Theme[] themes = vesence.module.Theme.values();
            for (vesence.module.Theme theme : themes) {
                float[] r = CompactGuiRender.themeCellRect(theme, cXt, cYt, cWt, scrollOffT);
                if (CompactGuiRender.isHovered(mouseX, mouseY, r[0], r[1], r[2], r[3])) {
                    applyTheme(theme);
                    return true;
                }
            }
            return true;
        }

        if (CompactGuiScreen.clientSelected && CompactGuiScreen.searchText.isEmpty()) {
            float cPadC = 4;
            float cXc = panelX + cPadC;
            float cYc = panelY + cPadC;
            float cWc = panelW - cPadC * 2 - 4;
            float scrollOffC = CompactGuiScreen.clientScroll.getScroll();
            float curY = cYc + scrollOffC;
            List<Setting<?>> settings = vesence.ui.clickgui.compact.client.ClientSettings.getSettings();
            for (int i = 0; i < settings.size(); i++) {
                Setting<?> setting = settings.get(i);
                float sH = vesence.ui.clickgui.compact.client.CompactGuiRenderClientSetting
                        .getSettingHeight(renderer, setting, cWc);
                if (CompactGuiRender.isHovered(mouseX, mouseY, cXc, curY, cWc, sH)) {
                    return vesence.ui.clickgui.compact.client.CompactGuiRenderClientSetting.handleClick(
                            renderer, setting, cXc, curY, cWc, mouseX, mouseY, button);
                }
                curY += sH
                        + setting.getLayoutGap(CompactGuiRenderSetting.SETTING_GAP);
            }
            return true;
        }

        float cPad = 4;
        float cX = panelX + cPad;
        float cY = panelY + cPad;
        float cW = panelW - cPad * 2;
        float listW = CompactGuiRender.getModuleListWidth(cW);
        float listY = CompactGuiRender.getModuleListY(cY);
        float settingsX = CompactGuiRender.getModuleSettingsX(cX, cW);
        float settingsW = CompactGuiRender.getModuleSettingsWidth(cW);

        if (CompactGuiRender.isHovered(mouseX, mouseY, settingsX, cY, settingsW,
                panelH - cPad * 2)) {
            return handleModuleSettingsClick(renderer, mouseX, mouseY, button,
                    settingsX, cY, settingsW, panelH - cPad * 2);
        }

        if (CompactGuiRender.isHudScaleCardVisible()
                && CompactGuiRender.isHovered(mouseX, mouseY,
                cX, cY, listW, CompactGuiRender.HUD_SCALE_CARD_H)) {
            var scale = CompactGuiRender.getHudScaleSetting();
            if (scale != null && button == 0) {
                CompactGuiMouseClickedSetting.handleSettingClick(
                        renderer, scale, cX + 5f, cY + 5f, listW - 10f,
                        mouseX, mouseY, button);
            }
            return true;
        }

        float scrollOff = CompactGuiScreen.moduleScroll.getScroll();
        CompactGuiRender.ModuleListLayout layout = CompactGuiRender.buildModuleLayout(renderer, cX, listY, listW);

        for (CompactGuiRender.ModuleCardLayout card : layout.cards) {
            Module mod = card.module;
            float colW = card.width;
            float cardH = card.height;
            float cardX = CompactGuiRender.getDisplayedCardX(mod, card.x);
            float cardY = CompactGuiRender.getDisplayedCardY(mod, card.y) + scrollOff;

            if (CompactGuiRender.isHovered(mouseX, mouseY, cardX, cardY, colW, cardH)) {
                float pad = CompactGuiScreen.MODULE_CARD_PADDING;
                float bindY = cardY + pad + 18
                        + CompactGuiScreen.MODULE_DIVIDER_GAP + 3;

                if (button == 0) {
                    if (mod.supportsBinds() && CompactGuiRender.isHovered(mouseX, mouseY,
                            cardX + 1f, bindY, colW - 2f, 13f)) {
                        if (mod.binding) {
                            mod.binding = false;
                            GuiScreen.activeModuleBind = null;
                            GuiScreen.getModuleBindAnimation(mod).run(0.0, 0.2, Easings.SINE_OUT);
                        } else {
                            if (GuiScreen.activeModuleBind != null) {
                                GuiScreen.activeModuleBind.binding = false;
                                GuiScreen.getModuleBindAnimation(GuiScreen.activeModuleBind).run(0.0, 0.2, Easings.SINE_OUT);
                            }
                            GuiScreen.activeModuleBind = mod;
                            mod.binding = true;
                            GuiScreen.getModuleBindAnimation(mod).run(1.0, 0.2, Easings.SINE_OUT);
                        }
                        return true;
                    }

                    mod.toggle();
                    return true;
                }
                if (button == 1) {
                    vesence.utils.render.utils.SoundUtil.playUi("switchcategory", 0.2F);
                    CompactGuiScreen.selectModule(mod);
                    return true;
                }
                if (button == 2 && mod.supportsBinds()) {
                    if (mod.binding) {
                        mod.binding = false;
                        GuiScreen.activeModuleBind = null;
                        GuiScreen.getModuleBindAnimation(mod).run(0.0, 1.0, Easings.SINE_OUT);
                    } else {
                        if (GuiScreen.activeModuleBind != null) {
                            GuiScreen.activeModuleBind.binding = false;
                            GuiScreen.getModuleBindAnimation(GuiScreen.activeModuleBind).run(0.0, 1.0, Easings.SINE_OUT);
                        }
                        GuiScreen.activeModuleBind = mod;
                        mod.binding = true;
                        GuiScreen.getModuleBindAnimation(mod).run(1.0, 1.0, Easings.SINE_OUT);
                    }
                    return true;
                }
            }
        }

        return false;
    }

    private static boolean handleModuleSettingsClick(Renderer2D renderer, int mouseX, int mouseY, int button,
                                                     float x, float y, float w, float h) {
        Module module = CompactGuiScreen.selectedModule;
        if (module == null || CompactGuiScreen.settingsContentAnim.get() < 0.75f) return true;

        float pad = 5f;
        float contentX = x + pad;
        float contentY = y + CompactGuiScreen.MODULE_SETTINGS_HEADER_H;
        float contentW = w - pad * 2f;
        float contentH = h - CompactGuiScreen.MODULE_SETTINGS_HEADER_H - pad;
        if (!CompactGuiRender.isHovered(mouseX, mouseY, contentX, contentY, contentW, contentH)) {
            return true;
        }

        float settingY = contentY + CompactGuiScreen.settingsScroll.getScroll();
        List<Setting<?>> settings = module.getSettingsForGUI();
        for (int i = 0; i < settings.size(); i++) {
            Setting<?> setting = settings.get(i);
            float settingH = CompactGuiRender.getSettingHeight(renderer, setting, contentW);
            boolean visible = settingY + settingH >= contentY && settingY <= contentY + contentH;
            if (visible && CompactGuiRender.isHovered(mouseX, mouseY,
                    contentX, settingY, contentW, settingH)) {
                return vesence.ui.clickgui.compact.setting.CompactGuiMouseClickedSetting.handleSettingClick(
                        renderer, setting, contentX, settingY, contentW, mouseX, mouseY, button);
            }
            settingY += settingH
                    + setting.getLayoutGap(CompactGuiRenderSetting.SETTING_GAP);
        }
        return true;
    }

    private static void applyTheme(vesence.module.Theme theme) {
        try {
            if (Vesence.get != null && Vesence.get.manager != null) {
                vesence.module.impl.visuals.ThemeModule tm =
                        (vesence.module.impl.visuals.ThemeModule) Vesence.get.manager.get(vesence.module.impl.visuals.ThemeModule.class);
                if (tm != null && tm.theme != null) {
                    tm.theme.set(theme);
                    vesence.module.impl.misc.ClickGui.useThemeColors();

                    if (Vesence.get.guiManager != null) {
                        Vesence.get.guiManager.setGuiTheme(theme);
                    }
                    if (Vesence.get.configManager != null) Vesence.get.configManager.autoSave();
                }
            }
        } catch (Exception ignored) {}
    }

    public static boolean mouseScrolled(double rawMouseX, double rawMouseY, double horizontalAmount, double verticalAmount) {
        double mouseX = CompactGuiScreen.toGuiX(rawMouseX, rawMouseY);
        double mouseY = CompactGuiScreen.toGuiY(rawMouseY);
        float gx = CompactGuiScreen.x;
        float gy = CompactGuiScreen.y;
        float gw = CompactGuiScreen.GUI_W;
        float gh = CompactGuiScreen.GUI_H;

        boolean sliderMode = isSliderAdjustKeyDown();

        if (sliderMode && CompactGuiScreen.scrollCapturedSlider != null
                && System.currentTimeMillis() - CompactGuiScreen.scrollCaptureTime <= CompactGuiScreen.SCROLL_CAPTURE_WINDOW_MS) {
            scrollSliderValue(CompactGuiScreen.scrollCapturedSlider, verticalAmount);
            CompactGuiScreen.scrollCaptureTime = System.currentTimeMillis();
            return true;
        }

        if (CompactModuleWindow.handleScroll((float) mouseX, (float) mouseY, verticalAmount)) {
            return true;
        }

        if (!CompactGuiRender.isHovered((float) mouseX, (float) mouseY, gx, gy, gw, gh)) {
            CompactGuiScreen.scrollCapturedSlider = null;
            return false;
        }
        float rpx = gx + CompactGuiScreen.LEFT_PANEL_W + CompactGuiScreen.LEFT_PANEL_GAP * 2;
        float rpy = gy + CompactGuiScreen.LEFT_PANEL_GAP;
        float rpw = CompactGuiScreen.RIGHT_PANEL_W;
        float rph = gh - CompactGuiScreen.LEFT_PANEL_GAP * 2;

         if (CompactGuiRender.isHovered((float) mouseX, (float) mouseY, rpx, rpy, rpw, rph)) {
             if (CompactGuiScreen.isSidebarPlaceholderContentSelected()
                     && CompactGuiScreen.searchText.isEmpty()) {
                CompactGuiScreen.scrollCapturedSlider = null;
                return true;
            }

            Renderer2D renderer = Vesence.getRenderer();
            float contentX = rpx + 4f;
            float contentY = rpy + 4f;
            float contentW = rpw - 8f;
            float listW = CompactGuiRender.getModuleListWidth(contentW);
            float settingsX = CompactGuiRender.getModuleSettingsX(contentX, contentW);
            float settingsW = CompactGuiRender.getModuleSettingsWidth(contentW);
            boolean moduleView = !(CompactGuiScreen.clientSelected && CompactGuiScreen.searchText.isEmpty())
                    && !(CompactGuiScreen.themeSelected && CompactGuiScreen.searchText.isEmpty());
            boolean overSettings = moduleView && CompactGuiRender.isHovered((float) mouseX, (float) mouseY,
                    settingsX, contentY, settingsW, rph - 8f);

            if (sliderMode && renderer != null) {
                if (CompactGuiScreen.clientSelected && CompactGuiScreen.searchText.isEmpty()) {
                    if (scrollClientSlider(renderer, (int) mouseX, (int) mouseY, rpx, rpy, rpw, verticalAmount)) {
                        return true;
                    }
                } else if (CompactGuiRender.isHudScaleCardVisible()
                        && CompactGuiRender.isHovered((float) mouseX, (float) mouseY,
                        contentX, contentY, listW, CompactGuiRender.HUD_SCALE_CARD_H)) {
                    var scale = CompactGuiRender.getHudScaleSetting();
                    if (scale != null) {
                        scrollSliderValue(scale, verticalAmount);
                        CompactGuiScreen.scrollCapturedSlider = scale;
                        CompactGuiScreen.scrollCaptureTime = System.currentTimeMillis();
                    }
                    return true;
                } else if (overSettings) {
                    if (scrollModuleSlider(renderer, (int) mouseX, (int) mouseY, rpx, rpy, rpw, verticalAmount)) {
                        return true;
                    }
                }

                return true;
            }

            CompactGuiScreen.scrollCapturedSlider = null;
            if (CompactGuiScreen.clientSelected && CompactGuiScreen.searchText.isEmpty()) {
                CompactGuiScreen.clientScroll.handleScroll(verticalAmount);
            } else if (overSettings) {
                CompactGuiScreen.settingsScroll.handleScroll(verticalAmount);
            } else {
                CompactGuiScreen.moduleScroll.handleScroll(verticalAmount);
            }
            return true;
        }

        return false;
    }

    private static boolean isSliderAdjustKeyDown() {
        long h = MinecraftClient.getInstance().getWindow().getHandle();
        return org.lwjgl.glfw.GLFW.glfwGetKey(h, org.lwjgl.glfw.GLFW.GLFW_KEY_LEFT_SHIFT) == org.lwjgl.glfw.GLFW.GLFW_PRESS
                || org.lwjgl.glfw.GLFW.glfwGetKey(h, org.lwjgl.glfw.GLFW.GLFW_KEY_RIGHT_SHIFT) == org.lwjgl.glfw.GLFW.GLFW_PRESS;
    }

    private static boolean scrollClientSlider(Renderer2D renderer, int mouseX, int mouseY,
                                              float panelX, float panelY, float panelW, double amount) {
        float cPadC = 4;
        float cXc = panelX + cPadC;
        float cYc = panelY + cPadC;
        float cWc = panelW - cPadC * 2 - 4;
        float scrollOffC = CompactGuiScreen.clientScroll.getScroll();
        float curY = cYc + scrollOffC;
        List<Setting<?>> settings = vesence.ui.clickgui.compact.client.ClientSettings.getSettings();
        for (int i = 0; i < settings.size(); i++) {
            Setting<?> setting = settings.get(i);
            float sH = vesence.ui.clickgui.compact.client.CompactGuiRenderClientSetting
                    .getSettingHeight(renderer, setting, cWc);
            if (setting instanceof vesence.module.api.setting.impl.SliderSetting ss
                    && CompactGuiRender.isHovered(mouseX, mouseY, cXc, curY, cWc, sH)) {
                scrollSliderValue(ss, amount);
                CompactGuiScreen.scrollCapturedSlider = ss;
                CompactGuiScreen.scrollCaptureTime = System.currentTimeMillis();
                return true;
            }
            curY += sH
                    + setting.getLayoutGap(CompactGuiRenderSetting.SETTING_GAP);
        }
        return false;
    }

    private static boolean scrollModuleSlider(Renderer2D renderer, int mouseX, int mouseY,
                                             float panelX, float panelY, float panelW, double amount) {
        Module module = CompactGuiScreen.selectedModule;
        if (module == null) return false;

        float cPad = 4f;
        float cX = panelX + cPad;
        float cY = panelY + cPad;
        float cW = panelW - cPad * 2f;
        float settingsX = CompactGuiRender.getModuleSettingsX(cX, cW);
        float settingsW = CompactGuiRender.getModuleSettingsWidth(cW);
        float pad = 5f;
        float contentX = settingsX + pad;
        float contentY = cY + CompactGuiScreen.MODULE_SETTINGS_HEADER_H;
        float contentW = settingsW - pad * 2f;
        float settingY = contentY + 5f + CompactGuiScreen.settingsScroll.getScroll();

        List<Setting<?>> settings = module.getSettingsForGUI();
        for (int i = 0; i < settings.size(); i++) {
            Setting<?> setting = settings.get(i);
            float settingH = CompactGuiRender.getSettingHeight(renderer, setting, contentW);
            if (setting instanceof vesence.module.api.setting.impl.SliderSetting ss
                    && CompactGuiRender.isHovered(mouseX, mouseY, contentX, settingY, contentW, settingH)) {
                scrollSliderValue(ss, amount);
                CompactGuiScreen.scrollCapturedSlider = ss;
                CompactGuiScreen.scrollCaptureTime = System.currentTimeMillis();
                return true;
            }
            settingY += settingH
                    + setting.getLayoutGap(CompactGuiRenderSetting.SETTING_GAP);
        }
        return false;
    }

    private static void scrollSliderValue(vesence.module.api.setting.impl.SliderSetting ss, double dir) {
        double step = ss.increment * (dir > 0 ? 1 : -1);
        double v = ss.current + step;
        v = Math.round((v - ss.minimum) / ss.increment) * ss.increment + ss.minimum;
        v = Math.max(ss.minimum, Math.min(ss.maximum, v));
        if (v != ss.current) {
            ss.current = v;
            vesence.utils.render.utils.SoundUtil.playUi("slider", 0.12F, 45L);
            if (Vesence.get != null && Vesence.get.configManager != null) {
                Vesence.get.configManager.autoSave();
            }
        }
    }

    public static boolean charTyped(char ch, int modifiers) {

        if (GuiScreen.editingSliderSetting != null) {
            vesence.module.api.setting.impl.SliderSetting es = GuiScreen.editingSliderSetting;
            if ((ch >= '0' && ch <= '9') || ch == '.' || ch == ',' || ch == '-') {
                if (GuiScreen.textSelectAll) {
                    es.editBuffer = "";
                    GuiScreen.textSelectAll = false;
                }
                if (es.editBuffer.length() < 12) {
                    es.editBuffer += ch;
                    vesence.utils.render.utils.SoundUtil.playUi("typing", 0.1F);
                }
                return true;
            }
            return true;
        }

        if (!CompactGuiScreen.searchActive) return false;

        if (ch >= 32) {
            if (CompactGuiScreen.searchSelectAll) {
                CompactGuiScreen.searchText = "";
                CompactGuiScreen.searchSelectAll = false;
            }
            if (CompactGuiScreen.searchText.length() < 64) {
                CompactGuiScreen.searchText += ch;
                CompactGuiScreen.moduleScroll.reset();
                CompactGuiScreen.onSearchChanged();
                vesence.utils.render.utils.SoundUtil.playUi("searchtyping", 0.1F);
            }
            return true;
        }
        return false;
    }

    public static boolean keyPressed(int key, int scancode, int modifiers) {
        if (GuiScreen.activeModuleBind != null) {
            return false;
        }

        if (GuiScreen.editingSliderSetting != null) {
            vesence.module.api.setting.impl.SliderSetting es = GuiScreen.editingSliderSetting;
            boolean ctrl = ClipboardUtil.isCtrl(modifiers);
            if (ctrl && key == GLFW.GLFW_KEY_A) {
                GuiScreen.textSelectAll = !es.editBuffer.isEmpty();
                return true;
            }
            if (ctrl && key == GLFW.GLFW_KEY_C) {
                if (!es.editBuffer.isEmpty()) ClipboardUtil.set(es.editBuffer);
                return true;
            }
            if (ctrl && key == GLFW.GLFW_KEY_X) {
                if (!es.editBuffer.isEmpty()) {
                    ClipboardUtil.set(es.editBuffer);
                    es.editBuffer = "";
                }
                GuiScreen.textSelectAll = false;
                return true;
            }
            if (ctrl && key == GLFW.GLFW_KEY_V) {
                String base = GuiScreen.textSelectAll ? "" : es.editBuffer;
                es.editBuffer = ClipboardUtil.appendFiltered(base, ClipboardUtil.get(), 12, ClipboardUtil.MODE_NUMERIC);
                GuiScreen.textSelectAll = false;
                return true;
            }
            if (key == 257 || key == 335) {
                GuiScreen.textSelectAll = false;
                vesence.ui.clickgui.compact.setting.CompactGuiMouseClickedSetting.commitSliderEdit(es);
                return true;
            }
            if (key == 256) {
                GuiScreen.textSelectAll = false;
                vesence.ui.clickgui.compact.setting.CompactGuiMouseClickedSetting.cancelSliderEdit(es);
                return true;
            }
            if (key == 259) {
                if (GuiScreen.textSelectAll) {
                    es.editBuffer = "";
                    GuiScreen.textSelectAll = false;
                } else if (!es.editBuffer.isEmpty()) {
                    es.editBuffer = ctrl ? "" : es.editBuffer.substring(0, es.editBuffer.length() - 1);
                }
                return true;
            }
            return true;
        }

        if (key == org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE && CompactModuleWindow.anyOpen()) {
            CompactModuleWindow.closeTop();
            return true;
        }

        if (key == org.lwjgl.glfw.GLFW.GLFW_KEY_F && (modifiers & org.lwjgl.glfw.GLFW.GLFW_MOD_CONTROL) != 0) {
            CompactGuiScreen.selectMainView(CompactGuiScreen.MainView.MODULES);
            CompactGuiScreen.searchActive = true;
            return true;
        }

        if (GuiScreen.activeBindSetting != null) {
            if (GuiScreen.activeBindSetting instanceof vesence.module.impl.delta.assistant.DeltaBindSetting) {
                GuiScreen.activeBindSetting.key = key;
                GuiScreen.activeBindSetting.active = false;
                GuiScreen.activeBindSetting = null;
                if (Vesence.get.configManager != null) Vesence.get.configManager.autoSave();
            } else if (key == 256) {
                GuiScreen.activeBindSetting.active = false;
                GuiScreen.activeBindSetting = null;
            } else if (key == 261) {
                GuiScreen.activeBindSetting.key = -1;
                GuiScreen.activeBindSetting.active = false;
                GuiScreen.activeBindSetting = null;
                if (Vesence.get.configManager != null) Vesence.get.configManager.autoSave();
            } else {
                GuiScreen.activeBindSetting.key = key;
                GuiScreen.activeBindSetting.active = false;
                GuiScreen.activeBindSetting = null;
                if (Vesence.get.configManager != null) Vesence.get.configManager.autoSave();
            }
            return true;
        }

        if (GuiScreen.activeStringSetting != null) {
            if (key == 256) {
                GuiScreen.activeStringSetting.active = false;
                GuiScreen.activeStringSetting = null;
                vesence.utils.player.MovementManager.getInstance().unlockMovement("StringSetting");
                if (Vesence.get.configManager != null) Vesence.get.configManager.autoSave();
                return true;
            }
            if (key == 259) {
                if (!GuiScreen.activeStringSetting.input.isEmpty()) {
                    GuiScreen.activeStringSetting.input = GuiScreen.activeStringSetting.input.substring(0, GuiScreen.activeStringSetting.input.length() - 1);
                    if (Vesence.get.configManager != null) Vesence.get.configManager.autoSave();
                }
                return true;
            }
        }

        if (!CompactGuiScreen.searchActive) return false;

        boolean ctrl = ClipboardUtil.isCtrl(modifiers);
        if (ctrl && key == GLFW.GLFW_KEY_A) {
            CompactGuiScreen.searchSelectAll = !CompactGuiScreen.searchText.isEmpty();
            return true;
        }
        if (ctrl && key == GLFW.GLFW_KEY_C) {
            if (!CompactGuiScreen.searchText.isEmpty()) ClipboardUtil.set(CompactGuiScreen.searchText);
            return true;
        }
        if (ctrl && key == GLFW.GLFW_KEY_X) {
            if (!CompactGuiScreen.searchText.isEmpty()) {
                ClipboardUtil.set(CompactGuiScreen.searchText);
                CompactGuiScreen.searchText = "";
                CompactGuiScreen.moduleScroll.reset();
                CompactGuiScreen.onSearchChanged();
            }
            CompactGuiScreen.searchSelectAll = false;
            return true;
        }
        if (ctrl && key == GLFW.GLFW_KEY_V) {
            String base = CompactGuiScreen.searchSelectAll ? "" : CompactGuiScreen.searchText;
            CompactGuiScreen.searchText = ClipboardUtil.appendFiltered(base, ClipboardUtil.get(), 64, ClipboardUtil.MODE_PRINTABLE);
            CompactGuiScreen.searchSelectAll = false;
            CompactGuiScreen.moduleScroll.reset();
                CompactGuiScreen.onSearchChanged();
            return true;
        }

        if (key == 259) {
            if (CompactGuiScreen.searchSelectAll) {
                CompactGuiScreen.searchText = "";
                CompactGuiScreen.searchSelectAll = false;
                CompactGuiScreen.moduleScroll.reset();
                CompactGuiScreen.onSearchChanged();
            } else if (!CompactGuiScreen.searchText.isEmpty()) {
                CompactGuiScreen.searchText = ctrl
                        ? ""
                        : CompactGuiScreen.searchText.substring(0, CompactGuiScreen.searchText.length() - 1);
                CompactGuiScreen.moduleScroll.reset();
                CompactGuiScreen.onSearchChanged();
            }
            return true;
        }
        if (key == 256) {
            if (CompactGuiScreen.searchActive) {
                CompactGuiScreen.searchActive = false;
                CompactGuiScreen.searchSelectAll = false;
                return true;
            }
        }

        return false;
    }
}
