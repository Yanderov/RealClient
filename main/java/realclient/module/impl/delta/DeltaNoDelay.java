package realclient.module.impl.delta;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.item.BlockItem;
import realclient.RealClient;
import realclient.event.EventInit;
import realclient.event.impl.EventUpdate;
import realclient.mixin.ClientPlayerInteractionManagerAccessor;
import realclient.mixin.LivingEntityAccessor;
import realclient.mixin.MinecraftClientAccessor;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.module.api.setting.impl.MultiBooleanSetting;

/** Full logic port of Delta 3.0.14 No Delay. */
@IModule(name = "NoDelay", description = "Убирает задержку у выбранных действий", category = Category.MOVEMENT, bind = -1)
@Environment(EnvType.CLIENT)
public final class DeltaNoDelay extends Module {
    private final MultiBooleanSetting disabledDelays = new MultiBooleanSetting("Отключить задержку на",
            new BooleanSetting("Поставку блоков", true),
            new BooleanSetting("Прыжки", true),
            new BooleanSetting("Слом блоков", false),
            new BooleanSetting("Быстрая установка", false));

    public DeltaNoDelay() {
        addSettings(disabledDelays);
    }

    @EventInit
    private void onTick(EventUpdate event) {
        if (mc.player == null) return;
        if (disabledDelays.get("Поставку блоков")
                && mc.player.getMainHandStack().getItem() instanceof BlockItem
                && !isDeltaScaffoldEnabled()) {
            ((MinecraftClientAccessor) (Object) mc).setItemUseCooldown(0);
        }
        if (disabledDelays.get("Прыжки")) {
            ((LivingEntityAccessor) (Object) mc.player).setJumpingCooldown(0);
        }
        if (disabledDelays.get("Слом блоков") && mc.interactionManager != null) {
            ((ClientPlayerInteractionManagerAccessor) (Object) mc.interactionManager).setBlockBreakingCooldown(0);
        }
        if (disabledDelays.get("Быстрая установка")) {
            // Fast Place: no right-click delay at all, for any held item.
            ((MinecraftClientAccessor) (Object) mc).setItemUseCooldown(0);
        }
    }

    private static boolean isDeltaScaffoldEnabled() {
        if (!RealClient.isModInitialized() || RealClient.get.manager == null) return false;
        Module scaffold = RealClient.get.manager.getByName("Scaffold");
        return scaffold != null && scaffold.enable;
    }
}
