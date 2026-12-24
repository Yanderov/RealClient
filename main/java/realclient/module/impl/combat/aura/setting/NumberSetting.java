package realclient.module.impl.combat.aura.setting;

import java.util.function.Supplier;
import realclient.module.api.setting.impl.SliderSetting;

public class NumberSetting extends SliderSetting {
    public NumberSetting(String name, String description, double value,
                            double minimum, double maximum, double increment) {
        super(name, value, minimum, maximum, increment);
        this.description = description;
    }

    public Double getValue() {
        return get();
    }

    public float getFloat() {
        return get().floatValue();
    }

    public int getInt() {
        return get().intValue();
    }

    public NumberSetting visibleWhen(Supplier<Boolean> visible) {
        hidden(() -> !Boolean.TRUE.equals(visible.get()));
        return this;
    }
}
