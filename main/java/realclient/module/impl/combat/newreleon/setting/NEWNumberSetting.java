package realclient.module.impl.combat.newreleon.setting;

import java.util.function.Supplier;
import realclient.module.api.setting.impl.SliderSetting;

public class NEWNumberSetting extends SliderSetting {
    public NEWNumberSetting(String name, String description, double value,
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

    public NEWNumberSetting visibleWhen(Supplier<Boolean> visible) {
        hidden(() -> !Boolean.TRUE.equals(visible.get()));
        return this;
    }
}
