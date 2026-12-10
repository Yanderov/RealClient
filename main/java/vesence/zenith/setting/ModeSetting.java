package vesence.zenith.setting;

import java.util.function.BooleanSupplier;

/** Mode list with the index based accessors the Zenith code expects. */
public class ModeSetting extends vesence.module.api.setting.impl.ModeSetting {
    public ModeSetting(String name, String current, String... options) {
        super(name, current, options);
    }

    public ModeSetting visible(BooleanSupplier visible) {
        this.hidden = () -> !visible.getAsBoolean();
        return this;
    }

    public int getIndex() {
        int found = this.modes.indexOf(this.currentMode);
        return found < 0 ? 0 : found;
    }

    public boolean isSelected(int index) {
        return getIndex() == index;
    }

    public boolean isSelected(String mode) {
        return this.is(mode);
    }

    public void set(String mode) {
        int found = this.modes.indexOf(mode);
        if (found >= 0) {
            this.currentMode = this.modes.get(found);
            this.index = found;
        }
    }
}
