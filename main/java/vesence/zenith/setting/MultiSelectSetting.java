package vesence.zenith.setting;

import java.util.function.BooleanSupplier;
import vesence.module.api.setting.impl.MultiBooleanSetting;

/** Multi-select list (Zenith MultiSelectSetting) on top of the client's MultiBooleanSetting. */
public class MultiSelectSetting extends MultiBooleanSetting {
    public MultiSelectSetting(String name, Option... options) {
        super(name, options);
    }

    public MultiSelectSetting visible(BooleanSupplier visible) {
        this.hidden = () -> !visible.getAsBoolean();
        return this;
    }

    public boolean isValidValue(int index) {
        return index >= 0 && index < this.settings.size() && this.settings.get(index).get();
    }

    /** True when the option with this name is enabled. */
    public boolean isValidText(String name) {
        return this.get(name);
    }

    public static class Option extends BooleanSetting {
        public Option(String name, boolean enabled) {
            super(name, enabled);
        }
    }
}
