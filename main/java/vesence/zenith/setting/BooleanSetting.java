package vesence.zenith.setting;

import java.util.function.BooleanSupplier;

/** Toggle with the accessors the Zenith code expects. */
public class BooleanSetting extends vesence.module.api.setting.impl.BooleanSetting {
    public BooleanSetting(String name, boolean enabled) {
        super(name, enabled);
    }

    public BooleanSetting visible(BooleanSupplier visible) {
        this.hidden = () -> !visible.getAsBoolean();
        return this;
    }

    public BooleanSetting desc(String description) {
        this.description(description);
        return this;
    }

    public boolean isEnabled() {
        return this.get();
    }

    public void setEnabled(boolean enabled) {
        this.set(enabled);
    }
}
