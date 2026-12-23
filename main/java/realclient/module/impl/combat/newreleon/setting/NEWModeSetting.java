package realclient.module.impl.combat.newreleon.setting;

import java.util.function.Supplier;
import realclient.module.api.setting.impl.ModeSetting;

public class NEWModeSetting extends ModeSetting {
    public NEWModeSetting(String name, String description, String defaultValue, String... modes) {
        super(name, defaultValue, modes);
        this.description = description;
    }

    public String getValue() {
        return get();
    }

    public boolean isSelected(String mode) {
        return is(mode);
    }

    public NEWModeSetting visibleWhen(Supplier<Boolean> visible) {
        hidden(() -> !Boolean.TRUE.equals(visible.get()));
        return this;
    }
}
