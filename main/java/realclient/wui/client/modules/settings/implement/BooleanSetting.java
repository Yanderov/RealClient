package realclient.wui.client.modules.settings.implement;

import java.util.function.Supplier;
import realclient.wui.client.modules.settings.Setting;

public class BooleanSetting extends Setting {
    private final realclient.module.api.setting.impl.BooleanSetting backing;

    public BooleanSetting(String name, boolean state) {
        this(new realclient.module.api.setting.impl.BooleanSetting(name, state));
    }

    public BooleanSetting(realclient.module.api.setting.impl.BooleanSetting backing) {
        super(backing.name);
        this.backing = backing;
    }

    public static BooleanSetting of(String name, boolean state) {
        return new BooleanSetting(name, state);
    }

    public boolean isState() {
        return backing.get();
    }

    public void setState(boolean state) {
        backing.set(state);
    }

    public BooleanSetting visible(Supplier<Boolean> state) {
        this.visible = state;
        return this;
    }

    @Override
    public realclient.module.api.setting.impl.BooleanSetting backing() {
        return backing;
    }
}
