package realclient.utils.silentrot.setting;

import java.util.function.Supplier;

public class ModeSetting extends realclient.module.api.setting.impl.ModeSetting implements SilentSetting {
    private String configKey;
    private Runnable listener;
    private String lastValue;

    public ModeSetting(String name, String value, String... options) {
        super(name, value, options);
        this.lastValue = this.currentMode;
    }

    public String getValue() {
        return this.currentMode;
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
    public ModeSetting configKey(String key) {
        this.configKey = key;
        return this;
    }

    @Override
    public ModeSetting visibleWhen(Supplier<Boolean> visible) {
        Supplier<Boolean> previous = this.hidden;
        this.hidden = () -> Boolean.TRUE.equals(previous.get()) || !visible.get();
        return this;
    }

    @Override
    public ModeSetting setChangeListener(Runnable listener) {
        this.listener = listener;
        return this;
    }

    @Override
    public void pollChange() {
        if (!this.currentMode.equals(this.lastValue)) {
            this.lastValue = this.currentMode;
            if (this.listener != null) {
                this.listener.run();
            }
        }
    }
}
