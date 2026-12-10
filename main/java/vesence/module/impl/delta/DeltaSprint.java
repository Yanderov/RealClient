package vesence.module.impl.delta;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.entity.effect.StatusEffects;
import vesence.event.EventInit;
import vesence.event.impl.EventUpdate;
import vesence.module.api.Category;
import vesence.module.api.IModule;
import vesence.module.api.Module;

/** Full logic port of Delta 3.0.14 Sprint. */
@IModule(name = "Sprint", description = "Автоматически включает спринт при движении", category = Category.MOVEMENT, bind = -1)
@Environment(EnvType.CLIENT)
public final class DeltaSprint extends Module {
    @EventInit
    private void onTick(EventUpdate event) {
        if (mc.player == null || mc.player.input == null) return;
        mc.player.setSprinting(mc.player.input.getMovementInput().y > 0.0F
                && !mc.player.hasStatusEffect(StatusEffects.BLINDNESS)
                && (mc.player.getAbilities().invulnerable
                || mc.player.getHungerManager().getFoodLevel() > 6));
    }
}
