package realclient.module.impl.player;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.entity.effect.StatusEffects;
import realclient.event.EventInit;
import realclient.event.impl.EventUpdate;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;

@IModule(
        name = "NoJumpBoost",
        description = "Убирает эффект усиления прыжка",
        category = Category.PLAYER,
        bind = -1
)
@Environment(EnvType.CLIENT)
public final class NoJumpBoost extends Module {
    @EventInit
    public void onTick(EventUpdate event) {
        if (mc.player != null && mc.player.hasStatusEffect(StatusEffects.JUMP_BOOST)) {
            mc.player.removeStatusEffect(StatusEffects.JUMP_BOOST);
        }
    }
}
