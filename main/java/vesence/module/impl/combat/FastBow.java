package vesence.module.impl.combat;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.item.BowItem;
import vesence.event.EventInit;
import vesence.event.impl.EventUpdate;
import vesence.module.api.Category;
import vesence.module.api.IModule;
import vesence.module.api.Module;
import vesence.module.api.setting.Setting;
import vesence.module.api.setting.impl.SliderSetting;

/** Removes the bow draw delay (ported from Dimasik's FastBow). */
@IModule(name = "FastBow", description = "Убирает задержку при стрельбе из лука", category = Category.COMBAT, bind = -1)
@Environment(EnvType.CLIENT)
public final class FastBow extends Module {
    private final SliderSetting delay = new SliderSetting("Задержка", 3.0, 1.0, 10.0, 1.0);

    public FastBow() {
        addSettings(new Setting[]{delay});
    }

    @EventInit
    public void onTick(EventUpdate event) {
        if (mc.player == null || mc.interactionManager == null) return;
        if (mc.player.getMainHandStack().getItem() instanceof BowItem
                && mc.player.isUsingItem()
                && mc.player.getItemUseTime() >= delay.get().intValue()) {
            mc.interactionManager.stopUsingItem(mc.player);
        }
    }
}
