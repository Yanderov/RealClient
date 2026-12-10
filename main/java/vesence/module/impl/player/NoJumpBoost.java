package vesence.module.impl.player;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.entity.effect.StatusEffects;
import vesence.event.EventInit;
import vesence.event.impl.EventUpdate;
import vesence.module.api.Category;
import vesence.module.api.IModule;
import vesence.module.api.Module;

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
