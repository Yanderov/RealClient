package vesence.module.impl.misc;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.network.packet.c2s.play.PlayerActionC2SPacket;
import net.minecraft.util.math.BlockPos;
import vesence.event.EventInit;
import vesence.event.impl.EventPacket;
import vesence.event.impl.EventUpdate;
import vesence.mixin.ClientPlayerInteractionManagerAccessor;
import vesence.module.api.Category;
import vesence.module.api.IModule;
import vesence.module.api.Module;
import vesence.module.api.setting.Setting;
import vesence.module.api.setting.impl.BooleanSetting;
import vesence.module.api.setting.impl.ModeSetting;
import vesence.module.api.setting.impl.SliderSetting;

/** Ported from Zenith: no break cooldown, optional air mode with speed multiplier and a packet bypass. */
@IModule(name = "FastBreak", description = "Быстрое разрушение блоков", category = Category.PLAYER, bind = -1)
@Environment(EnvType.CLIENT)
public final class FastBreak extends Module {
    public static FastBreak INSTANCE;

    private final ModeSetting mode = new ModeSetting("Режим", "Обычный", "Обычный", "В воздухе");
    private final SliderSetting breakDamage = new SliderSetting("Урон при копании", 0.7, 0.1, 1.0, 0.05);
    private final SliderSetting airMultiplier = new SliderSetting("Множитель в воздухе", 5.0, 1.0, 10.0, 0.1);
    private final BooleanSetting bypass = new BooleanSetting("Обход", true);

    public FastBreak() {
        INSTANCE = this;
        breakDamage.hidden(() -> !mode.is("В воздухе"));
        airMultiplier.hidden(() -> !mode.is("В воздухе"));
        addSettings(new Setting[]{mode, breakDamage, airMultiplier, bypass});
    }

    @EventInit
    public void onUpdate(EventUpdate event) {
        if (mc.player == null || mc.world == null || mc.interactionManager == null) return;
        ClientPlayerInteractionManagerAccessor manager = (ClientPlayerInteractionManagerAccessor) mc.interactionManager;
        if (mode.is("Обычный")) {
            manager.setBlockBreakingCooldown(0);
            if (manager.getCurrentBreakingProgress() > 0.0F) {
                manager.setCurrentBreakingProgress(1.0F);
            }
        } else if (!mc.player.isOnGround()) {
            manager.setBlockBreakingCooldown(0);
            if (manager.getCurrentBreakingProgress() >= breakDamage.get().floatValue()) {
                manager.setCurrentBreakingProgress(1.0F);
            }
        }
    }

    @EventInit
    public void onPacket(EventPacket event) {
        if (!bypass.get() || !event.isSend() || mc.getNetworkHandler() == null) return;
        if (event.getPacket() instanceof PlayerActionC2SPacket packet
                && packet.getAction() == PlayerActionC2SPacket.Action.START_DESTROY_BLOCK) {
            BlockPos pos = packet.getPos();
            if (pos != null) {
                mc.getNetworkHandler().sendPacket(new PlayerActionC2SPacket(
                        PlayerActionC2SPacket.Action.STOP_DESTROY_BLOCK, pos.up(), packet.getDirection()));
            }
        }
    }

    /** Zenith's air mode divides the mining speed by this multiplier. */
    public boolean airMode() {
        return this.enable && mode.is("В воздухе");
    }

    public float airMultiplier() {
        return airMultiplier.get().floatValue();
    }
}
