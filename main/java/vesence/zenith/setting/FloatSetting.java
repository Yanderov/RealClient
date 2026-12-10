package vesence.zenith.setting;

import java.util.function.BooleanSupplier;
import vesence.module.api.setting.impl.SliderSetting;

/** Slider with the float accessors the Zenith code expects. */
public class FloatSetting extends SliderSetting {
    public FloatSetting(String name, float value, float min, float max, float step) {
        super(name, value, min, max, step);
    }

    public FloatSetting visible(BooleanSupplier visible) {
        this.hidden = () -> !visible.getAsBoolean();
        return this;
    }

    public FloatSetting desc(String description) {
        this.description = description;
        return this;
    }

    public float getValue() {
        return (float) this.current;
    }
}
