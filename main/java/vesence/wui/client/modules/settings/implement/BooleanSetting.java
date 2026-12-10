package vesence.wui.client.modules.settings.implement;

import java.util.function.Supplier;
import vesence.wui.client.modules.settings.Setting;

public class BooleanSetting extends Setting {
    private final vesence.module.api.setting.impl.BooleanSetting backing;

    public BooleanSetting(String name, boolean state) {
        this(new vesence.module.api.setting.impl.BooleanSetting(name, state));
    }

    public BooleanSetting(vesence.module.api.setting.impl.BooleanSetting backing) {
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
    public vesence.module.api.setting.impl.BooleanSetting backing() {
        return backing;
    }
}
