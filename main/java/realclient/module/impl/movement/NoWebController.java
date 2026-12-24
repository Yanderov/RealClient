package realclient.module.impl.movement;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.block.AbstractBlock;
import net.minecraft.block.Blocks;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;

/**
 * Dimasik NoWebController: when enabled, cobweb outline/collision/interaction
 * shapes are emptied (see WebIgnoreBlockStateMixin graft), so objects behind
 * cobwebs can be interacted with.
 */
@IModule(name = "NoWebController", description = "Позволяет взаимодействовать с объектами сквозь паутину", category = Category.MOVEMENT, bind = -1)
@Environment(EnvType.CLIENT)
public class NoWebController extends Module {
    private static NoWebController instance;

    public NoWebController() {
        instance = this;
    }

    public static NoWebController getInstance() {
        return instance;
    }

    public static boolean isCobwebBypass(AbstractBlock.AbstractBlockState state) {
        return instance != null && instance.enable && state != null && state.isOf(Blocks.COBWEB);
    }
}
