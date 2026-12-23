package realclient.wui.client.modules.settings.implement;

import java.util.function.Supplier;
import realclient.wui.client.modules.settings.Setting;

/** Bridge for a classic ButtonSetting: a clickable row that runs its action. */
public class ActionSetting extends Setting {
    private final realclient.module.api.setting.impl.ButtonSetting backing;

    public ActionSetting(String name, Runnable action) {
        this(new realclient.module.api.setting.impl.ButtonSetting(name, action));
    }

    public ActionSetting(realclient.module.api.setting.impl.ButtonSetting backing) {
        super(backing.name);
        this.backing = backing;
    }

    public void press() {
        backing.press();
    }

    public ActionSetting visible(Supplier<Boolean> state) {
        this.visible = state;
        return this;
    }

    @Override
    public realclient.module.api.setting.impl.ButtonSetting backing() {
        return backing;
    }
}
