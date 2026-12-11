package vesence.module.impl.misc;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import vesence.event.EventInit;
import vesence.event.impl.EventUpdate;
import vesence.mixin.ClientPlayerInteractionManagerAccessor;
import vesence.module.api.Category;
import vesence.module.api.IModule;
import vesence.module.api.Module;
import vesence.module.api.setting.Setting;
import vesence.module.api.setting.impl.SliderSetting;

/**
 * Fast block breaking (ported from Dimasik's FastBreak): no break cooldown, and once the
 * breaking progress passes the speed threshold it is completed instantly.
 */
@IModule(name = "FastBreak", description = "Позволяет быстро ломать блоки", category = Category.MISC, bind = -1)
@Environment(EnvType.CLIENT)
public final class FastBreak extends Module {
    public static FastBreak INSTANCE;

    private final SliderSetting speed = new SliderSetting("Скорость", 0.8, 0.1, 1.0, 0.1);

    public FastBreak() {
        INSTANCE = this;
        addSettings(new Setting[]{speed});
    }

    @EventInit
    public void onUpdate(EventUpdate event) {
        if (mc.player == null || mc.world == null || mc.interactionManager == null) return;
        ClientPlayerInteractionManagerAccessor manager = (ClientPlayerInteractionManagerAccessor) mc.interactionManager;
        manager.setBlockBreakingCooldown(0);
        if (manager.getCurrentBreakingProgress() > speed.get().floatValue()) {
            manager.setCurrentBreakingProgress(1.0F);
        }
    }

    // Kept for PlayerEntityMixin compatibility; Dimasik's FastBreak has no air mode.
    public boolean airMode() {
        return false;
    }

    public float airMultiplier() {
        return 1.0F;
    }
}
