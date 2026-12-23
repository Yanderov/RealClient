package realclient.module.impl.combat.newreleon.setting;

import realclient.module.api.setting.impl.BindSettings;

public final class NEWBindSetting extends BindSettings {
    public NEWBindSetting(String name, String description, NEWKeyBind value) {
        super(name, encode(value));
        this.description = description;
    }

    public NEWKeyBind getValue() {
        int value = get();
        return value <= -100 ? NEWKeyBind.mouse(-value - 100) : NEWKeyBind.keyboard(value);
    }

    public boolean isVisible() {
        return !Boolean.TRUE.equals(hidden.get());
    }

    private static int encode(NEWKeyBind bind) {
        if (bind == null || !bind.isBound()) return -1;
        return bind.getType() == NEWInputType.MOUSE ? -100 - bind.getCode() : bind.getCode();
    }
}
