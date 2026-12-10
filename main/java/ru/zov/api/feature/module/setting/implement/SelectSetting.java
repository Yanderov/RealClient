package ru.zov.api.feature.module.setting.implement;

import java.util.Arrays;
import java.util.List;
import java.util.function.Supplier;
import ru.zov.api.feature.module.setting.Setting;

public class SelectSetting extends Setting {
    private String selected;
    private List<String> list = List.of();
    public SelectSetting(String name, String description) { super(name, description); }
    public SelectSetting value(String... values) { list = Arrays.asList(values); selected = list.getFirst(); return this; }
    public SelectSetting selected(String value) { selected = value; return this; }
    public String getSelected() { return selected; }
    public List<String> getList() { return list; }
    public SelectSetting visible(Supplier<Boolean> visible) { setVisible(visible); return this; }
}
