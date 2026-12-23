package realclient.module.api.setting.impl;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import realclient.module.api.setting.Setting;
import realclient.utils.render.math.animation.anim.util.Animation2;

import java.util.function.Supplier;

@Environment(EnvType.CLIENT)
public class ButtonSetting extends Setting<Void> {
    private Runnable action;
    public final Animation2 hoverAnimation = new Animation2();

    public ButtonSetting(String name, Runnable action) {
        super(name);
        this.action = action;
    }

    public void press() {
        if (this.action != null) this.action.run();
    }

    public ButtonSetting action(Runnable action) {
        this.action = action;
        return this;
    }

    public ButtonSetting hidden(Supplier<Boolean> hidden) {
        this.hidden = hidden;
        return this;
    }
}
