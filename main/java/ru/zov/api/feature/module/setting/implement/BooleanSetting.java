package ru.zov.api.feature.module.setting.implement;

import java.util.function.Supplier;
import ru.zov.api.feature.module.setting.Setting;

public class BooleanSetting extends Setting {
    private boolean value;
    public BooleanSetting(String name, String description) { super(name, description); }
    public boolean isValue() { return value; }
    public BooleanSetting setValue(boolean value) { this.value = value; return this; }
    public BooleanSetting visible(Supplier<Boolean> visible) { setVisible(visible); return this; }
}
