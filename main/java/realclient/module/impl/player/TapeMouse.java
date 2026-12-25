package realclient.module.impl.player;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import realclient.event.EventInit;
import realclient.event.impl.EventUpdate;
import realclient.mixin.aura.MinecraftClientInvoker;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.Setting;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.module.api.setting.impl.ModeSetting;
import realclient.module.api.setting.impl.SliderSetting;

/** Clicks the left or right mouse button by itself with the chosen pause between clicks (up to 40 s). */
@IModule(name = "TapeMouse", description = "Clicks LMB or RMB itself with the selected cooldown", category = Category.PLAYER, bind = -1)
@Environment(EnvType.CLIENT)
public final class TapeMouse extends Module {
    private final ModeSetting button = new ModeSetting("Button", "LMB", "LMB", "RMB");
    private final SliderSetting cooldown = new SliderSetting("Cooldown (sec)", 1.0, 0.05, 40.0, 0.05);
    private final BooleanSetting pauseInScreens = new BooleanSetting("Pause In Menu", true);

    /** Last click per player session: the foreground and background bots tick this module
     *  alternately, and one shared timestamp throttled (or double-fired) the other session. */
    private final java.util.Map<Object, Long> lastClickByPlayer = new java.util.IdentityHashMap<>();

    public TapeMouse() {
        addSettings(new Setting[]{button, cooldown, pauseInScreens});
    }

    @Override
    public void onEnable() {
        super.onEnable();
        lastClickByPlayer.clear();
    }

    @EventInit
    public void onUpdate(EventUpdate event) {
        if (mc.player == null || mc.world == null || mc.interactionManager == null) return;
        if (pauseInScreens.get() && mc.currentScreen != null && !realclient.bots.BotContext.background()) return;
        long now = System.currentTimeMillis();
        long lastClickAt = lastClickByPlayer.getOrDefault(mc.player, 0L);
        if (now - lastClickAt < (long) (cooldown.get() * 1000.0)) return;
        lastClickByPlayer.put(mc.player, now);
        MinecraftClientInvoker client = (MinecraftClientInvoker) mc;
        if (button.is("RMB")) {
            if (!mc.player.isUsingItem()) client.realclient$invokeDoItemUse();
        } else {
            // Vanilla sets attackCooldown=10000 on every tick while any screen is open
            // (BotsScreen included) and only drains it 1/tick: doAttack then refuses for
            // ~8 minutes. An autoclicker must not inherit that stake.
            mc.attackCooldown = 0;
            client.crit$invokeDoAttack();
        }
    }
}
