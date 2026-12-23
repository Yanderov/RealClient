package realclient.wui.client.ui.clickgui;

import net.minecraft.client.util.Window;
import org.lwjgl.glfw.GLFW;
import realclient.wui.api.QClient;
import realclient.wui.api.utils.input.KeyBoardUtils;
import realclient.wui.api.utils.math.HoveringUtils;
import realclient.wui.api.utils.render.fonts.msdf.Font;
import realclient.wui.api.utils.render.fonts.msdf.Fonts;
import realclient.wui.client.modules.Module;
import realclient.wui.client.modules.settings.Setting;
import realclient.wui.client.modules.settings.implement.BindSetting;
import realclient.wui.client.modules.settings.implement.BooleanSetting;
import realclient.wui.client.modules.settings.implement.ColorSetting;
import realclient.wui.client.modules.settings.implement.FloatSetting;
import realclient.wui.client.modules.settings.implement.ListSetting;
import realclient.wui.client.modules.settings.implement.ModeSetting;
import realclient.wui.client.modules.settings.implement.TextSetting;

import java.util.List;

public class ClickGuiInputHandler implements QClient {
    private final ClickGuiState state;
    private final ClickGuiThemeSelector themeSelector;

    public ClickGuiInputHandler(ClickGuiState state, ClickGuiThemeSelector themeSelector) {
        this.state = state;
        this.themeSelector = themeSelector;
    }

    public boolean mouseClicked(double mouseX, double mouseY, int button, Window window) {
        if (window != null && button == 0) {
            int categoryCount = Module.ModuleCategory.values().length;
            float searchW = getSearchWidth();
            float searchX = ClickGuiLayout.getSearchX(state.getX(), categoryCount, searchW);
            float searchY = ClickGuiLayout.getSearchY(state.getY() + state.getRenderOffsetY());
            boolean searchHovered = HoveringUtils.isHovered(mouseX, mouseY, searchX, searchY, searchW, ClickGuiLayout.SEARCH_HEIGHT);
            state.setSearchActive(searchHovered);
            if (searchHovered) {
                state.setEditingTextSetting(null);
                state.startSearchSelection(getSearchIndexAt(mouseX, searchX));
                return true;
            }
        }

        if (state.getBindingModule() != null && button >= 2) {
            state.getBindingModule().setKey(KeyBoardUtils.createMouseBind(button));
            state.setBindingModule(null);
            return true;
        }

        if (state.getBindingSetting() != null && button >= 2) {
            state.getBindingSetting().setKey(KeyBoardUtils.createMouseBind(button));
            state.setBindingSetting(null);
            return true;
        }

        state.setEditingTextSetting(null);

        if (themeSelector.handleClick(window, mouseX, mouseY, button, state.getRenderOffsetY())) {
            return true;
        }

        Module.ModuleCategory[] categories = Module.ModuleCategory.values();
        for (int i = 0; i < categories.length; i++) {
            Module.ModuleCategory category = categories[i];
            float panelX = ClickGuiLayout.getCategoryPanelX(state.getX(), i);
            float contentY = ClickGuiLayout.getContentY(state.getY() + state.getRenderOffsetY());
            float contentHeight = ClickGuiLayout.getContentHeight();

            if (!HoveringUtils.isHovered(mouseX, mouseY, panelX, contentY, ClickGuiLayout.WIDTH, contentHeight)) {
                continue;
            }

            float moduleY = contentY + state.getScroll(category);
            for (Module module : state.getModules(category)) {
                float openProgress = state.getOpenProgress(module);
                float moduleHeight = ClickGuiLayout.getModuleHeight(module, openProgress);
                if (HoveringUtils.isHovered(mouseX, mouseY, panelX + ClickGuiLayout.MODULE_PADDING, moduleY, ClickGuiLayout.MODULE_INNER_WIDTH, ClickGuiLayout.MODULE_HEADER_HEIGHT)) {
                    if (button == 0) {
                        module.toggle();
                        return true;
                    }
                    if (button == 1) {
                        boolean willOpen = !module.isOpen();
                        realclient.utils.render.utils.SoundUtil.playUi(module.getSettings().isEmpty() ? "no-settings" : willOpen ? "module_settings_open" : "module_settings_close", 0.14F, 80L);
                        module.setOpen(!module.isOpen());
                        state.clampScroll(category, contentHeight);
                        return true;
                    }
                    if (button == 2) {
                        state.setBindingModule(module);
                        return true;
                    }
                    return true;
                }

                if (module.isOpen() && openProgress > 0.1f) {
                    List<Setting> settings = module.getSettings();
                    if (settings != null && handleSettingClick(mouseX, mouseY, button, panelX, moduleY, settings)) {
                        return true;
                    }
                }

                moduleY += ClickGuiLayout.MODULE_GAP + moduleHeight;
            }
        }

        return false;
    }

    public boolean mouseReleased(int button) {
        state.endColorDrag();
        state.stopSearchSelection();
        if (button == 0) {
            for (Module module : state.getAllModules()) {
                List<Setting> settings = module.getSettings();
                if (settings == null) {
                    continue;
                }
                for (Setting setting : settings) {
                    if (setting instanceof FloatSetting floatSetting) {
                        floatSetting.setActive(false);
                        state.endSliderDrag(floatSetting);
                    }
                }
            }
        }
        return false;
    }

    public boolean mouseDragged(double mouseX, double mouseY, int button) {
        if (button != 0 || !state.isSearchActive() || !state.isSearchDragging()) {
            return false;
        }

        int categoryCount = Module.ModuleCategory.values().length;
        float searchX = ClickGuiLayout.getSearchX(state.getX(), categoryCount, getSearchWidth());
        state.updateSearchSelection(getSearchIndexAt(mouseX, searchX));
        return true;
    }

    public boolean mouseScrolled(double mouseX, double mouseY, double verticalAmount) {
        Module.ModuleCategory[] categories = Module.ModuleCategory.values();
        for (int i = 0; i < categories.length; i++) {
            Module.ModuleCategory category = categories[i];
            float panelX = ClickGuiLayout.getCategoryPanelX(state.getX(), i);
            float contentY = ClickGuiLayout.getContentY(state.getY() + state.getRenderOffsetY());
            float contentHeight = ClickGuiLayout.getContentHeight();
            if (HoveringUtils.isHovered(mouseX, mouseY, panelX, contentY, ClickGuiLayout.WIDTH, contentHeight)) {
                state.addScroll(category, verticalAmount, contentHeight);
                return true;
            }
        }
        return false;
    }

    public boolean keyPressed(int keyCode, int modifiers) {
        if (state.getEditingTextSetting() != null) {
            TextSetting textSetting = state.getEditingTextSetting();
            if (keyCode == GLFW.GLFW_KEY_ESCAPE || keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
                state.setEditingTextSetting(null);
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_BACKSPACE) {
                String current = textSetting.get();
                if (current != null && !current.isEmpty()) {
                    textSetting.setText(current.substring(0, current.length() - 1));
                }
                return true;
            }
            return true;
        }

        if (state.isSearchActive()) {
            if ((modifiers & GLFW.GLFW_MOD_CONTROL) != 0) {
                if (keyCode == GLFW.GLFW_KEY_A) {
                    state.selectAllSearchText();
                    return true;
                }
                if (keyCode == GLFW.GLFW_KEY_C) {
                    if (state.hasSearchSelection() && mc != null && mc.keyboard != null) {
                        mc.keyboard.setClipboard(state.getSelectedSearchText());
                    }
                    return true;
                }
                if (keyCode == GLFW.GLFW_KEY_V) {
                    if (mc != null && mc.keyboard != null) {
                        state.replaceSearchSelection(mc.keyboard.getClipboard());
                    }
                    return true;
                }
                if (keyCode == GLFW.GLFW_KEY_Z) {
                    state.restoreSearchUndo();
                    return true;
                }
            }
            if (keyCode == GLFW.GLFW_KEY_ESCAPE || keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
                state.setSearchActive(false);
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_BACKSPACE) {
                state.removeLastSearchChar();
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_DELETE) {
                state.clearSearchText();
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_LEFT) {
                state.setSearchCursor(state.getSearchCursor() - 1, (modifiers & GLFW.GLFW_MOD_SHIFT) != 0);
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_RIGHT) {
                state.setSearchCursor(state.getSearchCursor() + 1, (modifiers & GLFW.GLFW_MOD_SHIFT) != 0);
                return true;
            }
        }

        if (state.getBindingModule() != null) {
            if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
                state.setBindingModule(null);
            } else if (keyCode == GLFW.GLFW_KEY_DELETE || keyCode == GLFW.GLFW_KEY_BACKSPACE) {
                state.getBindingModule().setKey(-1);
                state.setBindingModule(null);
            } else {
                state.getBindingModule().setKey(keyCode);
                state.setBindingModule(null);
            }
            return true;
        }

        if (state.getBindingSetting() != null) {
            if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
                state.setBindingSetting(null);
            } else if (keyCode == GLFW.GLFW_KEY_DELETE || keyCode == GLFW.GLFW_KEY_BACKSPACE) {
                state.getBindingSetting().setKey(-1);
                state.setBindingSetting(null);
            } else {
                state.getBindingSetting().setKey(keyCode);
                state.setBindingSetting(null);
            }
            return true;
        }

        return false;
    }

    public boolean charTyped(char chr) {
        if (state.getEditingTextSetting() != null) {
            if (!Character.isISOControl(chr)) {
                TextSetting textSetting = state.getEditingTextSetting();
                textSetting.setText(textSetting.get() + chr);
                realclient.utils.render.utils.SoundUtil.playUi("typing", 0.1F);
            }
            return true;
        }

        if (!state.isSearchActive()) {
            return false;
        }
        state.appendSearchChar(chr);
        realclient.utils.render.utils.SoundUtil.playUi("searchtyping", 0.1F);
        return true;
    }

    private int getSearchIndexAt(double mouseX, float searchX) {
        String text = state.getSearchText();
        float textX = searchX + ClickGuiLayout.SEARCH_TEXT_X;
        float localX = (float) mouseX - textX;
        if (localX <= 0f || text.isEmpty()) {
            return 0;
        }

        for (int i = 1; i <= text.length(); i++) {
            float previousWidth = issue(14).getWidth(text.substring(0, i - 1));
            float currentWidth = issue(14).getWidth(text.substring(0, i));
            float midpoint = previousWidth + (currentWidth - previousWidth) * 0.5f;
            if (localX < midpoint) {
                return i - 1;
            }
        }
        return text.length();
    }

    private float getSearchWidth() {
        String query = state.getSearchText();
        String text = query.isEmpty() ? "Search..." : query;
        float contentWidth = ClickGuiLayout.SEARCH_TEXT_X + issue(14).getWidth(text) + ClickGuiLayout.SEARCH_RIGHT_PADDING;
        return Math.max(ClickGuiLayout.SEARCH_WIDTH, contentWidth);
    }

    private boolean handleSettingClick(double mouseX, double mouseY, int button, float panelX, float moduleY, List<Setting> settings) {
        float settingYoffset = ClickGuiLayout.SETTING_START_Y;
        for (Setting setting : settings) {
            if (setting == null || !setting.visible()) {
                continue;
            }

            float settingY = moduleY + settingYoffset + ClickGuiLayout.SETTING_PADDING;
            if (setting instanceof BooleanSetting booleanSetting) {
                // Whole row toggles, not just the tiny switch: clicking the label used to do nothing.
                if (button == 0 && HoveringUtils.isHovered(mouseX, mouseY, panelX + ClickGuiLayout.SETTING_LEFT, settingY - 2, ClickGuiLayout.SETTING_RIGHT - ClickGuiLayout.SETTING_LEFT, ClickGuiLayout.BOOLEAN_HEIGHT + 2)) {
                    booleanSetting.setState(!booleanSetting.isState());
                    realclient.utils.render.utils.SoundUtil.playUi("typing", 0.25F, 40L);
                    return true;
                }
                settingYoffset += ClickGuiLayout.BOOLEAN_HEIGHT;
            } else if (setting instanceof TextSetting textSetting) {
                float boxWidth = ClickGuiLayout.SETTING_RIGHT - ClickGuiLayout.SETTING_LEFT;
                float boxX = panelX + ClickGuiLayout.SETTING_LEFT;
                if (button == 0 && HoveringUtils.isHovered(mouseX, mouseY, boxX, settingY + 12f, boxWidth, ClickGuiLayout.TEXT_BOX_HEIGHT)) {
                    state.setSearchActive(false);
                    state.stopSearchSelection();
                    state.setEditingTextSetting(textSetting);
                    return true;
                }
                settingYoffset += ClickGuiLayout.TEXT_SETTING_HEIGHT;
            } else if (setting instanceof FloatSetting floatSetting) {
                if (button == 0 && HoveringUtils.isHovered(mouseX, mouseY, panelX + ClickGuiLayout.SETTING_LEFT, settingY + 9, ClickGuiLayout.SLIDER_WIDTH, 6)) {
                    realclient.utils.render.utils.SoundUtil.playUi("slider", 0.12F, 45L);
                    floatSetting.setActive(true);
                    floatSetting.setValue(state.getSliderValue(floatSetting, panelX + ClickGuiLayout.SETTING_LEFT, mouseX));
                    state.beginSliderDrag(floatSetting, mouseX);
                    return true;
                }
                settingYoffset += ClickGuiLayout.FLOAT_HEIGHT;
            } else if (setting instanceof ModeSetting modeSetting) {
                if (button == 0 && HoveringUtils.isHovered(mouseX, mouseY, panelX + ClickGuiLayout.SETTING_LEFT, settingY - 2, ClickGuiLayout.CLICKABLE_WIDTH, 11)) {
                    ClickGuiLayout.toggleExpanded(modeSetting);
                    realclient.utils.render.utils.SoundUtil.playUi("typing", 0.25F, 40L);
                    return true;
                }
                float modeY = settingY + ClickGuiLayout.MODE_HEADER_HEIGHT;
                for (String mode : ClickGuiLayout.isExpanded(modeSetting) ? modeSetting.getMods() : java.util.List.<String>of()) {
                    if (button == 0 && HoveringUtils.isHovered(mouseX, mouseY, panelX + ClickGuiLayout.SETTING_LEFT, modeY - 2, ClickGuiLayout.CLICKABLE_WIDTH, ClickGuiLayout.OPTION_HEIGHT)) {
                        modeSetting.set(mode);
                        ClickGuiLayout.collapse(modeSetting);
                        realclient.utils.render.utils.SoundUtil.playUi("typing", 0.25F, 40L);
                        return true;
                    }
                    modeY += ClickGuiLayout.OPTION_HEIGHT;
                }
                settingYoffset += ClickGuiLayout.calculateModeSettingHeight(modeSetting);
            } else if (setting instanceof ListSetting listSetting) {
                if (button == 0 && HoveringUtils.isHovered(mouseX, mouseY, panelX + ClickGuiLayout.SETTING_LEFT, settingY - 2, ClickGuiLayout.CLICKABLE_WIDTH, 11)) {
                    ClickGuiLayout.toggleExpanded(listSetting);
                    realclient.utils.render.utils.SoundUtil.playUi("typing", 0.25F, 40L);
                    return true;
                }
                float listY = settingY + ClickGuiLayout.MODE_HEADER_HEIGHT;
                for (BooleanSetting entry : ClickGuiLayout.isExpanded(listSetting) ? listSetting.getSettings() : java.util.List.<BooleanSetting>of()) {
                    if (!entry.visible()) {
                        continue;
                    }
                    if (button == 0 && HoveringUtils.isHovered(mouseX, mouseY, panelX + ClickGuiLayout.SETTING_LEFT, listY - 2, ClickGuiLayout.CLICKABLE_WIDTH, ClickGuiLayout.OPTION_HEIGHT)) {
                        entry.setState(!entry.isState());
                        realclient.utils.render.utils.SoundUtil.playUi("typing", 0.25F, 40L);
                        return true;
                    }
                    listY += ClickGuiLayout.OPTION_HEIGHT;
                }
                settingYoffset += ClickGuiLayout.calculateListSettingHeight(listSetting);
            } else if (setting instanceof BindSetting bindSetting) {
                if (button == 0 && HoveringUtils.isHovered(mouseX, mouseY, panelX + ClickGuiLayout.SETTING_LEFT, settingY - 2, ClickGuiLayout.SETTING_RIGHT - ClickGuiLayout.SETTING_LEFT, ClickGuiLayout.BIND_HEIGHT + 2)) {
                    state.setBindingSetting(bindSetting);
                    return true;
                }
                settingYoffset += ClickGuiLayout.BIND_HEIGHT;
            } else if (setting instanceof ColorSetting colorSetting) {
                float colorW = ClickGuiLayout.SETTING_RIGHT - ClickGuiLayout.SETTING_LEFT;
                float paletteY = settingY + ClickGuiLayout.COLOR_HEADER_HEIGHT;
                float hueY = paletteY + ClickGuiLayout.COLOR_PALETTE_HEIGHT + ClickGuiLayout.COLOR_PANEL_GAP;
                float alphaY = hueY + ClickGuiLayout.COLOR_BAR_HEIGHT + 3f;
                if (button == 0 && HoveringUtils.isHovered(mouseX, mouseY, panelX + ClickGuiLayout.SETTING_LEFT, settingY - 2, colorW, ClickGuiLayout.COLOR_HEADER_HEIGHT + 2)) {
                    ClickGuiLayout.toggleExpanded(colorSetting);
                    realclient.utils.render.utils.SoundUtil.playUi("typing", 0.25F, 40L);
                    return true;
                }
                if (button == 0 && ClickGuiLayout.isExpanded(colorSetting)) {
                    int part = -1;
                    if (HoveringUtils.isHovered(mouseX, mouseY, panelX + ClickGuiLayout.SETTING_LEFT, paletteY - 2, colorW, ClickGuiLayout.COLOR_PALETTE_HEIGHT + 4)) {
                        part = 0;
                    } else if (HoveringUtils.isHovered(mouseX, mouseY, panelX + ClickGuiLayout.SETTING_LEFT, hueY - 2, colorW, ClickGuiLayout.COLOR_BAR_HEIGHT + 4)) {
                        part = 1;
                    } else if (HoveringUtils.isHovered(mouseX, mouseY, panelX + ClickGuiLayout.SETTING_LEFT, alphaY - 2, colorW, ClickGuiLayout.COLOR_BAR_HEIGHT + 4)) {
                        part = 2;
                    }
                    if (part >= 0) {
                        state.beginColorDrag(colorSetting, part, panelX, settingY);
                        state.updateColorDrag(colorSetting, mouseX, mouseY);
                        realclient.utils.render.utils.SoundUtil.playUi("slider", 0.12F, 45L);
                        return true;
                    }
                }
                settingYoffset += ClickGuiLayout.calculateColorSettingHeight(colorSetting);
            } else if (setting instanceof realclient.wui.client.modules.settings.implement.ActionSetting actionSetting) {
                float actionW = ClickGuiLayout.SETTING_RIGHT - ClickGuiLayout.SETTING_LEFT;
                if (button == 0 && HoveringUtils.isHovered(mouseX, mouseY, panelX + ClickGuiLayout.SETTING_LEFT, settingY - 1f,
                        actionW, ClickGuiLayout.ACTION_BOX_HEIGHT)) {
                    actionSetting.press();
                    realclient.utils.render.utils.SoundUtil.playUi("typing", 0.25F, 40L);
                    return true;
                }
                settingYoffset += ClickGuiLayout.ACTION_SETTING_HEIGHT;
            }
        }
        return false;
    }

    private Font issue(int size) {
        return Fonts.getFont("suisse", size);
    }
}
