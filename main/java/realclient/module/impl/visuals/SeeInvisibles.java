package realclient.module.impl.visuals;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.Setting;
import realclient.module.api.setting.impl.SliderSetting;

@IModule(name = "See Invisibles", description = "Видеть невидимых игроков", category = Category.VISUALS, bind = -1)
@Environment(EnvType.CLIENT)
public class SeeInvisibles extends Module {

    public static SliderSetting alpha = new SliderSetting("Прозрачность", 100.0, 0.0, 255.0, 1.0);

    public SeeInvisibles() {
        this.addSettings(new Setting[]{alpha});
    }
}
