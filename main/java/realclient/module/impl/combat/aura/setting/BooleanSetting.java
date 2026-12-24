package realclient.module.impl.combat.aura.setting;

import java.util.function.Supplier;

public class BooleanSetting extends realclient.module.api.setting.impl.BooleanSetting {
    public BooleanSetting(String name, String description, boolean value) {
        super(name, value);
        description(description);
    }

    public boolean getValue() {
        return get();
    }

    public BooleanSetting visibleWhen(Supplier<Boolean> visible) {
        hidden(() -> !Boolean.TRUE.equals(visible.get()));
        return this;
    }
}
