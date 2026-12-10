package vesence.module.impl.player;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import vesence.event.EventInit;
import vesence.event.impl.EventUpdate;
import vesence.mixin.newreleon.DeltaMinecraftClientInvoker;
import vesence.module.api.Category;
import vesence.module.api.IModule;
import vesence.module.api.Module;
import vesence.module.api.setting.Setting;
import vesence.module.api.setting.impl.BooleanSetting;
import vesence.module.api.setting.impl.ModeSetting;
import vesence.module.api.setting.impl.SliderSetting;

/** Clicks the left or right mouse button by itself with the chosen pause between clicks (up to 40 s). */
@IModule(name = "TapeMouse", description = "Сам кликает ЛКМ или ПКМ с выбранным кулдауном", category = Category.PLAYER, bind = -1)
@Environment(EnvType.CLIENT)
public final class TapeMouse extends Module {
    private final ModeSetting button = new ModeSetting("Кнопка", "ЛКМ", "ЛКМ", "ПКМ");
    private final SliderSetting cooldown = new SliderSetting("Кулдаун (сек)", 1.0, 0.05, 40.0, 0.05);
    private final BooleanSetting pauseInScreens = new BooleanSetting("Пауза в меню", true);

    private long lastClickAt;

    public TapeMouse() {
        addSettings(new Setting[]{button, cooldown, pauseInScreens});
    }

    @Override
    public void onEnable() {
        super.onEnable();
        lastClickAt = 0L;
    }

    @EventInit
    public void onUpdate(EventUpdate event) {
        if (mc.player == null || mc.world == null || mc.interactionManager == null) return;
        if (pauseInScreens.get() && mc.currentScreen != null) return;
        long now = System.currentTimeMillis();
        if (now - lastClickAt < (long) (cooldown.get() * 1000.0)) return;
        lastClickAt = now;
        DeltaMinecraftClientInvoker client = (DeltaMinecraftClientInvoker) mc;
        if (button.is("ПКМ")) {
            if (!mc.player.isUsingItem()) client.vesence$invokeDoItemUse();
        } else {
            client.deltaCrit$invokeDoAttack();
        }
    }
}
