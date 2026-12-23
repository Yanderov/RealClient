package realclient.wui.client.modules.settings.implement;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import realclient.module.api.setting.impl.MultiBooleanSetting;
import realclient.wui.client.modules.settings.Setting;

public class ListSetting extends Setting {
    public List<BooleanSetting> settings;
    private final MultiBooleanSetting backing;

    public ListSetting(String name, BooleanSetting... settings) {
        super(name);
        this.settings = List.of(settings);
        realclient.module.api.setting.impl.BooleanSetting[] backings = new realclient.module.api.setting.impl.BooleanSetting[settings.length];
        for (int i = 0; i < settings.length; i++) backings[i] = settings[i].backing();
        this.backing = new MultiBooleanSetting(name, backings);
    }

    public ListSetting(MultiBooleanSetting backing) {
        super(backing.name);
        this.backing = backing;
        List<BooleanSetting> list = new ArrayList<>();
        for (realclient.module.api.setting.impl.BooleanSetting option : backing.settings) list.add(new BooleanSetting(option));
        this.settings = List.copyOf(list);
    }

    public List<BooleanSetting> getSettings() {
        return settings;
    }

    public boolean is(String name) {
        return requireSetting(name).isState();
    }

    public void set(String name, boolean value) {
        requireSetting(name).setState(value);
    }

    public ListSetting visible(Supplier<Boolean> state) {
        this.visible = state;
        return this;
    }

    private BooleanSetting requireSetting(String name) {
        for (BooleanSetting option : this.settings) {
            if (option.name().equalsIgnoreCase(name)) return option;
        }
        throw new NullPointerException("Unknown list setting entry: " + name);
    }

    @Override
    public MultiBooleanSetting backing() {
        return backing;
    }
}
