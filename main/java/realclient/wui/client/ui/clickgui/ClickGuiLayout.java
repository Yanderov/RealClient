package realclient.wui.client.ui.clickgui;

import realclient.wui.client.modules.Module;
import realclient.wui.client.modules.settings.Setting;
import realclient.wui.client.modules.settings.implement.BindSetting;
import realclient.wui.client.modules.settings.implement.BooleanSetting;
import realclient.wui.client.modules.settings.implement.FloatSetting;
import realclient.wui.client.modules.settings.implement.ListSetting;
import realclient.wui.client.modules.settings.implement.ModeSetting;
import realclient.wui.client.modules.settings.implement.TextSetting;

import java.util.List;

public final class ClickGuiLayout {
    public static final float WIDTH = 110f;
    public static final float HEIGHT = 275f;
    public static final float CATEGORY_PANEL_STEP = 118f;

    public static final float THEME_PANEL_Y = 100f;
    public static final float THEME_PANEL_H = 15f;
    public static final float THEME_BOX_SIZE = 8f;
    public static final float THEME_BOX_GAP = 4f;
    public static final float THEME_BOX_RADIUS = 2f;
    public static final float THEME_SIDE_PADDING = 4f;

    public static final float MODULE_PADDING = 3f;
    public static final float MODULE_GAP = 4f;
    public static final float MODULE_HEADER_HEIGHT = 20f;
    public static final float MODULE_INNER_WIDTH = 103.5f;
    public static final float SETTING_START_Y = 20f;
    public static final float SETTING_PADDING = 4f;
    public static final float SETTING_BOTTOM_PADDING = 3f;
    public static final float SETTING_LEFT = 10f;
    public static final float SETTING_RIGHT = 99f;
    public static final float SLIDER_WIDTH = 89f;
    public static final float TEXT_SETTING_WIDTH = 42f;
    /** One row height per setting kind, shared by the renderer, the click handler and height math. */
    public static final float BOOLEAN_HEIGHT = 12f;
    public static final float BIND_HEIGHT = 14f;
    public static final float FLOAT_HEIGHT = 22f;
    public static final float MODE_HEADER_HEIGHT = 15f;
    public static final float OPTION_HEIGHT = 12f;
    /** Label (12) + input box (13) + gap (3): the box fits the 12px font snugly, no dead space. */
    public static final float TEXT_SETTING_HEIGHT = 28f;
    public static final float TEXT_BOX_HEIGHT = 13f;
    public static final float ACTION_SETTING_HEIGHT = 19f;
    public static final float ACTION_BOX_HEIGHT = 15f;
    /** Color picker: header row + collapsible panel (SV palette, hue bar, alpha bar). */
    public static final float COLOR_HEADER_HEIGHT = 14f;
    public static final float COLOR_PALETTE_HEIGHT = 30f;
    public static final float COLOR_BAR_HEIGHT = 5f;
    public static final float COLOR_PANEL_GAP = 4f;
    public static final float COLOR_PANEL_HEIGHT = COLOR_PALETTE_HEIGHT + COLOR_PANEL_GAP
            + COLOR_BAR_HEIGHT + 3f + COLOR_BAR_HEIGHT;
    public static final float CLICKABLE_WIDTH = 89f;
    public static final int SEARCH_MAX_CHARS = 24;
    public static final float SEARCH_WIDTH = 75f;
    public static final float SEARCH_HEIGHT = 18f;
    public static final float SEARCH_GAP = 8f;
    public static final float SEARCH_ICON_X = 3.5f;
    public static final float SEARCH_TEXT_X = 19f;
    public static final float SEARCH_RIGHT_PADDING = 8f;

    private ClickGuiLayout() {
    }

    public static float getTotalCategoriesWidth(int categoryCount) {
        return (WIDTH * categoryCount) + (8f * (categoryCount - 1));
    }

    public static float getCategoryPanelX(float x, int index) {
        return x + (index * CATEGORY_PANEL_STEP);
    }

    public static float getContentY(float y) {
        return y + 25f;
    }

    public static float getContentHeight() {
        return HEIGHT - 30f;
    }

    public static float getSearchX(float x, int categoryCount) {
        return x + (getTotalCategoriesWidth(categoryCount) / 2f) - (SEARCH_WIDTH / 2f);
    }

    public static float getSearchX(float x, int categoryCount, float searchWidth) {
        return x + (getTotalCategoriesWidth(categoryCount) / 2f) - (searchWidth / 2f);
    }

    public static float getSearchY(float y) {
        return y + HEIGHT + SEARCH_GAP;
    }

    public static boolean hasVisibleSettings(List<Setting> settings) {
        for (Setting setting : settings) {
            if (setting != null && setting.visible()) {
                return true;
            }
        }
        return false;
    }

    /** Mode and list settings are drop-downs: collapsed to one row until clicked. */
    private static final java.util.Map<Object, ExpansionState> EXPANDED = new java.util.IdentityHashMap<>();

    private static ExpansionState state(Object setting) {
        return EXPANDED.computeIfAbsent(setting, key -> new ExpansionState());
    }

    /** Eased 0..1 opening progress of a drop-down; advances with real time, so it is the same for layout and input. */
    public static float expansion(Object setting) {
        ExpansionState st = EXPANDED.get(setting);
        if (st == null) return 0f;
        long now = System.nanoTime();
        float dt = st.lastUpdateNanos == 0L ? 0f
                : Math.min(0.1f, (now - st.lastUpdateNanos) / 1.0E9f);
        st.lastUpdateNanos = now;
        float step = dt * 7.0f;
        st.progress = st.target > st.progress
                ? Math.min(st.target, st.progress + step)
                : Math.max(st.target, st.progress - step);
        float p = st.progress;
        return p * p * (3f - 2f * p);
    }

    public static boolean isExpanded(Object setting) {
        ExpansionState st = EXPANDED.get(setting);
        return st != null && st.target > 0.5f;
    }

    public static void toggleExpanded(Object setting) {
        ExpansionState st = state(setting);
        st.target = st.target > 0.5f ? 0f : 1f;
        st.lastUpdateNanos = System.nanoTime();
    }

    public static void collapse(Object setting) {
        ExpansionState st = EXPANDED.get(setting);
        if (st != null) {
            st.target = 0f;
            st.lastUpdateNanos = System.nanoTime();
        }
    }

    private static final class ExpansionState {
        private float target;
        private float progress;
        private long lastUpdateNanos;
    }

    public static float calculateModeSettingHeight(ModeSetting modeSetting) {
        return MODE_HEADER_HEIGHT + modeSetting.getMods().size() * OPTION_HEIGHT * expansion(modeSetting);
    }

    public static float calculateColorSettingHeight(realclient.wui.client.modules.settings.implement.ColorSetting colorSetting) {
        return COLOR_HEADER_HEIGHT + COLOR_PANEL_HEIGHT * expansion(colorSetting);
    }

    public static float calculateListSettingHeight(ListSetting listSetting) {
        int visibleCount = 0;
        for (BooleanSetting entry : listSetting.getSettings()) {
            if (entry.visible()) {
                visibleCount++;
            }
        }
        return MODE_HEADER_HEIGHT + visibleCount * OPTION_HEIGHT * expansion(listSetting);
    }

    public static float calculateSettingsHeight(Module module) {
        float height = 0f;
        List<Setting> settings = module.getSettings();
        if (settings == null || settings.isEmpty()) {
            return 0f;
        }

        boolean hasVisibleSetting = false;
        for (Setting setting : settings) {
            if (setting == null || !setting.visible()) {
                continue;
            }

            hasVisibleSetting = true;
            if (setting instanceof BooleanSetting) {
                height += BOOLEAN_HEIGHT;
            } else if (setting instanceof BindSetting) {
                height += BIND_HEIGHT;
            } else if (setting instanceof TextSetting) {
                height += TEXT_SETTING_HEIGHT;
            } else if (setting instanceof FloatSetting) {
                height += FLOAT_HEIGHT;
            } else if (setting instanceof ModeSetting modeSetting) {
                height += calculateModeSettingHeight(modeSetting);
            } else if (setting instanceof ListSetting listSetting) {
                height += calculateListSettingHeight(listSetting);
            } else if (setting instanceof realclient.wui.client.modules.settings.implement.ActionSetting) {
                height += ACTION_SETTING_HEIGHT;
            } else if (setting instanceof realclient.wui.client.modules.settings.implement.ColorSetting colorSetting) {
                height += calculateColorSettingHeight(colorSetting);
            }
        }

        if (hasVisibleSetting) {
            height += SETTING_BOTTOM_PADDING;
        }
        return height;
    }

    public static float getModuleHeight(Module module, float openProgress) {
        return MODULE_HEADER_HEIGHT + (calculateSettingsHeight(module) * openProgress);
    }
}
