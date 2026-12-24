package realclient.module.impl.combat.aura.setting;

import realclient.module.api.setting.impl.BindSettings;

public final class BindSetting extends BindSettings {
    public BindSetting(String name, String description, KeyBind value) {
        super(name, encode(value));
        this.description = description;
    }

    public KeyBind getValue() {
        int value = get();
        return value <= -100 ? KeyBind.mouse(-value - 100) : KeyBind.keyboard(value);
    }

    public boolean isVisible() {
        return !Boolean.TRUE.equals(hidden.get());
    }

    private static int encode(KeyBind bind) {
        if (bind == null || !bind.isBound()) return -1;
        return bind.getType() == InputType.MOUSE ? -100 - bind.getCode() : bind.getCode();
    }
}
