package realclient.utils.silentrot.setting;

import java.util.function.Supplier;
import realclient.module.api.setting.impl.SliderSetting;

public class NumberSetting extends SliderSetting implements SilentSetting {
    private String configKey;
    private Runnable listener;
    private double lastValue;

    public NumberSetting(String name, double value, double min, double max, double step) {
        super(name, value, min, max, step);
        this.lastValue = value;
    }

    public NumberSetting(String name, double value, double min, double max, double step, String suffix) {
        super(name, value, min, max, step, "%".equals(suffix));
        this.lastValue = value;
    }

    public Double getValue() {
        return this.current;
    }

    public float floatValue() {
        return (float) this.current;
    }

    public int intValue() {
        return (int) Math.round(this.current);
    }

    @Override
    public String getName() {
        return this.name;
    }

    @Override
    public String getConfigKey() {
        return this.configKey == null ? this.name : this.configKey;
    }

    @Override
    public NumberSetting configKey(String key) {
        this.configKey = key;
        return this;
    }

    @Override
    public NumberSetting visibleWhen(Supplier<Boolean> visible) {
        Supplier<Boolean> previous = this.hidden;
        this.hidden = () -> Boolean.TRUE.equals(previous.get()) || !visible.get();
        return this;
    }

    @Override
    public NumberSetting setChangeListener(Runnable listener) {
        this.listener = listener;
        return this;
    }

    @Override
    public void pollChange() {
        if (this.current != this.lastValue) {
            this.lastValue = this.current;
            if (this.listener != null) {
                this.listener.run();
            }
        }
    }
}
