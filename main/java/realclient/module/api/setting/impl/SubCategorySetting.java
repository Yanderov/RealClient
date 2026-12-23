package realclient.module.api.setting.impl;

import java.util.function.Supplier;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import realclient.module.api.setting.Setting;

@Environment(EnvType.CLIENT)
public class SubCategorySetting extends Setting<Object> {
    public SubCategorySetting(String name) {
        super(name);
    }

    public SubCategorySetting hidden(Supplier<Boolean> hidden) {
        this.hidden = hidden;
        return this;
    }
}
