package realclient.wui.client.modules.settings.implement;

import java.util.List;
import java.util.function.Supplier;
import realclient.wui.client.modules.settings.Setting;

public class ModeSetting extends Setting {
    private final realclient.module.api.setting.impl.ModeSetting backing;

    public ModeSetting(String name, String current, String... modes) {
        this(new realclient.module.api.setting.impl.ModeSetting(name, current, modes));
    }

    public ModeSetting(realclient.module.api.setting.impl.ModeSetting backing) {
        super(backing.name);
        this.backing = backing;
    }

    public List<String> getMods() {
        return backing.modes;
    }

    public String getCurrent() {
        return backing.get();
    }

    public int getIndex() {
        int index = backing.modes.indexOf(backing.get());
        return Math.max(0, index);
    }

    public void set(String selected) {
        int index = backing.modes.indexOf(selected);
        if (index < 0) return;
        backing.currentMode = selected;
        backing.index = index;
    }

    public boolean is(String mode) {
        return backing.is(mode);
    }

    public String displayMode(String mode) {
        return mode;
    }

    public String displayCurrent() {
        return getCurrent();
    }

    public ModeSetting visible(Supplier<Boolean> state) {
        this.visible = state;
        return this;
    }

    @Override
    public realclient.module.api.setting.impl.ModeSetting backing() {
        return backing;
    }
}
