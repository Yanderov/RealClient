package vesence.module.impl.movement;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import vesence.module.api.Category;
import vesence.module.api.IModule;
import vesence.module.api.Module;

/** Gates NoWeb's Break mode interact-through-web behaviour (ported from Dimasik's NoWebController). */
@IModule(name = "NoWebController", description = "Позволяет взаимодействовать с объектами сквозь паутину", category = Category.MOVEMENT, bind = -1)
@Environment(EnvType.CLIENT)
public final class NoWebController extends Module {
    public static NoWebController INSTANCE;

    public NoWebController() {
        INSTANCE = this;
    }
}
