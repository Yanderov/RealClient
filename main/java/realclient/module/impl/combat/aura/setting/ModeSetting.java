package realclient.module.impl.combat.aura.setting;

import java.util.function.Supplier;

public class ModeSetting extends realclient.module.api.setting.impl.ModeSetting {
    public ModeSetting(String name, String description, String defaultValue, String... modes) {
        super(name, defaultValue, modes);
        this.description = description;
    }

    public String getValue() {
        return get();
    }

    public boolean isSelected(String mode) {
        return is(mode);
    }

    public ModeSetting visibleWhen(Supplier<Boolean> visible) {
        hidden(() -> !Boolean.TRUE.equals(visible.get()));
        return this;
    }
}
