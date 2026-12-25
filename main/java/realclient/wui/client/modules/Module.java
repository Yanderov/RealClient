package realclient.wui.client.modules;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import realclient.module.api.Category;
import realclient.module.api.setting.impl.BindSettings;
import realclient.module.api.setting.impl.MultiBooleanSetting;
import realclient.module.api.setting.impl.SliderSetting;
import realclient.module.api.setting.impl.StringSetting;
import realclient.wui.api.QClient;
import realclient.wui.client.modules.settings.Setting;
import realclient.wui.client.modules.settings.implement.ActionSetting;
import realclient.wui.client.modules.settings.implement.BindSetting;
import realclient.wui.client.modules.settings.implement.BooleanSetting;
import realclient.wui.client.modules.settings.implement.FloatSetting;
import realclient.wui.client.modules.settings.implement.ListSetting;
import realclient.wui.client.modules.settings.implement.ModeSetting;
import realclient.wui.client.modules.settings.implement.TextSetting;

/**
 * Bridge for the wonderful GUI/HUD: wraps one of the client's modules with wonderful's Module API.
 * One bridge per client module, so GUI animation maps keyed by Module stay stable.
 */
public class Module implements QClient {
    public enum ModuleCategory {
        COMBAT("Combat", "b"),
        MOVEMENT("Movement", "c"),
        PLAYER("Player", "e"),
        PVE("PvE", "g"),
        RENDER("Render", "d"),
        MISC("Misc", "h");

        private final String name;
        private final String icons;

        ModuleCategory(String name, String icons) {
            this.name = name;
            this.icons = icons;
        }

        public String getName() {
            return name;
        }

        public String getIcons() {
            return icons;
        }
    }

    private static final Map<realclient.module.api.Module, Module> BRIDGES = new IdentityHashMap<>();

    private final realclient.module.api.Module handle;
    private boolean open;
    private final realclient.wui.api.utils.animation.AnimationUtils animka =
            new realclient.wui.api.utils.animation.AnimationUtils(60, 11, realclient.wui.api.utils.animation.Easings.LINEAR);
    private final realclient.wui.api.utils.animation.AnimationUtils arrayAnimka =
            new realclient.wui.api.utils.animation.AnimationUtils(0, 11, realclient.wui.api.utils.animation.Easings.LINEAR);

    public realclient.wui.api.utils.animation.AnimationUtils getAnimka() {
        return animka;
    }

    public realclient.wui.api.utils.animation.AnimationUtils getArrayAnimka() {
        return arrayAnimka;
    }
    private List<Setting> settings;
    private int settingsSourceSize = -1;

    protected Module(realclient.module.api.Module handle) {
        this.handle = handle;
        synchronized (Module.class) {
            BRIDGES.put(handle, this);
        }
    }

    /** Settings declared in wonderful code are stored in the client module they belong to. */
    protected void addSettings(Setting... list) {
        for (Setting setting : list) {
            handle.addSettings(setting.backing());
        }
        settings = null;
    }

    public static synchronized Module of(realclient.module.api.Module handle) {
        return BRIDGES.computeIfAbsent(handle, Module::new);
    }

    public realclient.module.api.Module handle() {
        return handle;
    }

    public String getName() {
        return handle.name;
    }

    public String getDisplayName() {
        return handle.name;
    }

    public String getDisplayDescription() {
        return handle.description == null ? "" : handle.description;
    }

    public ModuleCategory getCategory() {
        Category category = handle.category;
        if (category == null) return ModuleCategory.MISC;
        return switch (category) {
            case COMBAT -> ModuleCategory.COMBAT;
            case PVE -> ModuleCategory.PVE;
            case MOVEMENT -> ModuleCategory.MOVEMENT;
            case PLAYER -> ModuleCategory.PLAYER;
            case MISC -> ModuleCategory.MISC;
            default -> ModuleCategory.RENDER;
        };
    }

    public boolean isEnable() {
        return handle.enable;
    }

    public void toggle() {
        handle.toggle();
        if (realclient.RealClient.get != null && realclient.RealClient.get.configManager != null) {
            realclient.RealClient.get.configManager.autoSave();
        }
    }

    public int getKey() {
        return toWonderfulKey(handle.bind);
    }

    public void setKey(int key) {
        handle.bind = toClientKey(key);
    }

    /** Client mouse binds are -100-button, wonderful uses 1000+button; "none" is -1 (0 in the client too). */
    public static int toWonderfulKey(int clientKey) {
        if (clientKey <= -100) return 1000 + (-clientKey - 100);
        if (clientKey == 0) return -1;
        return clientKey;
    }

    public static int toClientKey(int wonderfulKey) {
        if (wonderfulKey >= 1000) return -100 - (wonderfulKey - 1000);
        return wonderfulKey;
    }

    public boolean isOpen() {
        return open;
    }

    public void setOpen(boolean open) {
        this.open = open;
    }

    /** Client settings shown as wonderful settings; types the wonderful GUI cannot show are left out. */
    public List<Setting> getSettings() {
        List<realclient.module.api.setting.Setting<?>> source = handle.getSettings();
        if (settings == null || settingsSourceSize != source.size()) {
            List<Setting> list = new ArrayList<>();
            for (realclient.module.api.setting.Setting<?> raw : source) {
                Setting bridged = bridge(raw);
                if (bridged != null) list.add(bridged);
            }
            settings = list;
            settingsSourceSize = source.size();
        }
        return settings;
    }

    private static Setting bridge(realclient.module.api.setting.Setting<?> raw) {
        if (raw instanceof realclient.module.api.setting.impl.ListSetting apiList) return new ListSetting(apiList);
        if (raw instanceof MultiBooleanSetting multi) return new ListSetting(multi);
        if (raw instanceof realclient.module.api.setting.impl.BooleanSetting bool) return new BooleanSetting(bool);
        if (raw instanceof SliderSetting slider) return new FloatSetting(slider);
        if (raw instanceof realclient.module.api.setting.impl.ModeSetting mode) return new ModeSetting(mode);
        if (raw instanceof BindSettings bind) return new BindSetting(bind);
        if (raw instanceof realclient.module.api.setting.impl.HueSetting hue) return new realclient.wui.client.modules.settings.implement.ColorSetting(hue);
        if (raw instanceof realclient.module.api.setting.impl.ButtonSetting button) return new ActionSetting(button);
        if (raw instanceof StringSetting text) return new TextSetting(text);
        return null;
    }
}
