package realclient.utils.silentrot.setting;

import java.util.function.Supplier;

public class BooleanSetting extends realclient.module.api.setting.impl.BooleanSetting implements SilentSetting {
    private String configKey;
    private Runnable listener;
    private boolean lastValue;

    public BooleanSetting(String name, boolean value) {
        super(name, value);
        this.lastValue = value;
    }

    public Boolean getValue() {
        return this.get();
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
    public BooleanSetting configKey(String key) {
        this.configKey = key;
        return this;
    }

    @Override
    public BooleanSetting visibleWhen(Supplier<Boolean> visible) {
        Supplier<Boolean> previous = this.hidden;
        this.hidden = () -> Boolean.TRUE.equals(previous.get()) || !visible.get();
        return this;
    }

    @Override
    public BooleanSetting setChangeListener(Runnable listener) {
        this.listener = listener;
        return this;
    }

    @Override
    public void pollChange() {
        boolean now = this.get();
        if (now != this.lastValue) {
            this.lastValue = now;
            if (this.listener != null) {
                this.listener.run();
            }
        }
    }
}
