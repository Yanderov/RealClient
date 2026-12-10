package ru.zov.api.feature.module.setting;

import java.util.function.Supplier;

public class Setting {
    private final String name;
    private final String description;
    private Supplier<Boolean> visible;

    public Setting(String name, String description) {
        this.name = name;
        this.description = description == null ? "" : description;
    }

    public String getName() { return name; }
    public String getDescription() { return description; }
    public boolean isVisible() { return visible == null || visible.get(); }
    public void setVisible(Supplier<Boolean> visible) { this.visible = visible; }
}
