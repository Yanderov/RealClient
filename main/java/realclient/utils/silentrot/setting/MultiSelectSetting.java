package realclient.utils.silentrot.setting;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.module.api.setting.impl.MultiBooleanSetting;

public class MultiSelectSetting extends MultiBooleanSetting implements SilentSetting {
    private String configKey;
    private Runnable listener;
    private String lastValue = "";

    public MultiSelectSetting(String name, List<String> selected, String... options) {
        super(name, build(selected, options));
        this.lastValue = snapshot();
    }

    private static BooleanSetting[] build(List<String> selected, String[] options) {
        List<BooleanSetting> list = new ArrayList<>();
        for (String option : options) {
            list.add(new BooleanSetting(option, selected.contains(option)));
        }
        return list.toArray(new BooleanSetting[0]);
    }

    public boolean isSelected(String option) {
        return this.get(option);
    }

    public List<String> getSelected() {
        List<String> out = new ArrayList<>();
        for (BooleanSetting s : this.settings) {
            if (s.get()) {
                out.add(s.name);
            }
        }
        return out;
    }

    private String snapshot() {
        return String.join(",", getSelected());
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
    public MultiSelectSetting configKey(String key) {
        this.configKey = key;
        return this;
    }

    @Override
    public MultiSelectSetting visibleWhen(Supplier<Boolean> visible) {
        Supplier<Boolean> previous = this.hidden;
        this.hidden = () -> Boolean.TRUE.equals(previous.get()) || !visible.get();
        return this;
    }

    @Override
    public MultiSelectSetting setChangeListener(Runnable listener) {
        this.listener = listener;
        return this;
    }

    @Override
    public void pollChange() {
        String now = snapshot();
        if (!now.equals(this.lastValue)) {
            this.lastValue = now;
            if (this.listener != null) {
                this.listener.run();
            }
        }
    }
}
