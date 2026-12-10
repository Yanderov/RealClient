package ru.zov.api.feature.module;

import ru.zov.api.feature.module.setting.SettingRepository;

public class Module extends SettingRepository {
    private final String name;
    private boolean state;

    public Module(String name, ModuleCategory category) { this.name = name; }
    public String getName() { return name; }
    public boolean isState() { return state; }

    public void setState(boolean state) {
        if (this.state == state) return;
        this.state = state;
        if (state) activate(); else deactivate();
    }

    public void toggleSilent(boolean state) { this.state = state; }
    public void activate() {}
    public void deactivate() {}
}
