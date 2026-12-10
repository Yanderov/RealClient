package vesence.wui.client.modules.settings.implement;

import java.util.function.Supplier;
import vesence.module.api.setting.impl.BindSettings;
import vesence.wui.client.modules.settings.Setting;

public class BindSetting extends Setting {
    private final BindSettings backing;

    public BindSetting(String name, int keyDefault) {
        this(new BindSettings(name, keyDefault));
    }

    public BindSetting(BindSettings backing) {
        super(backing.name);
        this.backing = backing;
    }

    public int getKey() {
        return vesence.wui.client.modules.Module.toWonderfulKey(backing.key);
    }

    public void setKey(int key) {
        backing.key = vesence.wui.client.modules.Module.toClientKey(key);
    }

    public BindSetting visible(Supplier<Boolean> state) {
        this.visible = state;
        return this;
    }

    @Override
    public BindSettings backing() {
        return backing;
    }
}
