package realclient.module.impl.world;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import realclient.event.EventInit;
import realclient.event.impl.BlockBreakingEvent;
import realclient.mixin.ClientPlayerInteractionManagerAccessor;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.impl.SliderSetting;

/** Dimasik FastBreak: zeroes the block-break cooldown and fast-forwards progress past the speed threshold. */
@IModule(name = "FastBreak", description = "Ускоряет ломание блоков", category = Category.MISC, bind = -1)
@Environment(EnvType.CLIENT)
public class FastBreak extends Module {
    private final SliderSetting speed = new SliderSetting("Скорость", 0.8, 0.1, 1.0, 0.1);

    public FastBreak() {
        this.addSettings(speed);
    }

    @EventInit
    public void onBlockBreakEvent(BlockBreakingEvent event) {
        if (mc.interactionManager != null) {
            ClientPlayerInteractionManagerAccessor accessor = (ClientPlayerInteractionManagerAccessor) mc.interactionManager;
            accessor.setBlockBreakingCooldown(0);
            if (accessor.getCurrentBreakingProgress() > speed.get().floatValue()) {
                accessor.setCurrentBreakingProgress(1.0F);
            }
        }
    }
}
