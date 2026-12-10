package ru.zov.api.feature.module.setting.implement;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Supplier;
import ru.zov.api.feature.module.setting.Setting;

public class MultiSelectSetting extends Setting {
    private List<String> list = List.of();
    private List<String> selected = new ArrayList<>();
    public MultiSelectSetting(String name, String description) { super(name, description); }
    public MultiSelectSetting value(String... values) { list = Arrays.asList(values); return this; }
    public MultiSelectSetting selected(String... values) { selected = new ArrayList<>(Arrays.asList(values)); return this; }
    public List<String> getList() { return list; }
    public List<String> getSelected() { return selected; }
    public MultiSelectSetting visible(Supplier<Boolean> visible) { setVisible(visible); return this; }
}
