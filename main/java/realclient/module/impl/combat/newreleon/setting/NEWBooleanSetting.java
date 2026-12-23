package realclient.module.impl.combat.newreleon.setting;

import java.util.function.Supplier;
import realclient.module.api.setting.impl.BooleanSetting;

public class NEWBooleanSetting extends BooleanSetting {
    public NEWBooleanSetting(String name, String description, boolean value) {
        super(name, value);
        description(description);
    }

    public boolean getValue() {
        return get();
    }

    public NEWBooleanSetting visibleWhen(Supplier<Boolean> visible) {
        hidden(() -> !Boolean.TRUE.equals(visible.get()));
        return this;
    }
}
