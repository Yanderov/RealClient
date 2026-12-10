package ru.zov.api.feature.module.setting;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class SettingRepository {
    private final List<Setting> settings = new ArrayList<>();

    protected void setup(Setting... values) {
        if (values != null) Collections.addAll(settings, values);
    }

    public List<Setting> getSettings() { return Collections.unmodifiableList(settings); }
}
