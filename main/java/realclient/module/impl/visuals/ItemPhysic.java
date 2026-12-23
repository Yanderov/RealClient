package realclient.module.impl.visuals;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;

@IModule(name = "Item Physic", description = "Физика выпавших предметов", category = Category.VISUALS, bind = -1)
@Environment(EnvType.CLIENT)
public class ItemPhysic extends Module {
    public ItemPhysic() {
        super();
    }
}
