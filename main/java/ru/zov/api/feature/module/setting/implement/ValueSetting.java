package ru.zov.api.feature.module.setting.implement;

import java.util.function.Supplier;
import ru.zov.api.feature.module.setting.Setting;

public class ValueSetting extends Setting {
    private float value;
    private float min;
    private float max;
    public ValueSetting(String name, String description) { super(name, description); }
    public ValueSetting range(float min, float max) { this.min = min; this.max = max; return this; }
    public ValueSetting setValue(float value) { this.value = value; return this; }
    public float getValue() { return value; }
    public float getMin() { return min; }
    public float getMax() { return max; }
    public ValueSetting visible(Supplier<Boolean> visible) { setVisible(visible); return this; }
}
