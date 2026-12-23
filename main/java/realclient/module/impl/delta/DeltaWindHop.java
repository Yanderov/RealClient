package realclient.module.impl.delta;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.item.Items;
import net.minecraft.network.packet.c2s.play.PlayerInteractItemC2SPacket;
import realclient.event.EventInit;
import realclient.event.impl.EventPacket;
import realclient.event.impl.EventUpdate;
import realclient.event.player.EventInput;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.impl.BooleanSetting;

/** Full logic port of Delta 3.0.14 Wind Hop. */
@IModule(name = "Wind Hop", description = "Прыжок после заряда ветра", category = Category.MOVEMENT, bind = -1)
@Environment(EnvType.CLIENT)
public final class DeltaWindHop extends Module {
    private final BooleanSetting rotateHeadDown = new BooleanSetting("Поворачивать голову вниз", true);
    private int jumpTicks = -1;

    public DeltaWindHop() {
        addSettings(rotateHeadDown);
    }

    public boolean shouldRotateHeadDown() {
        return rotateHeadDown.get();
    }

    @EventInit
    private void onPacket(EventPacket event) {
        if (!event.isSend() || mc.player == null) return;
        if (event.getPacket() instanceof PlayerInteractItemC2SPacket packet
                && mc.player.getStackInHand(packet.getHand()).isOf(Items.WIND_CHARGE)) {
            jumpTicks = 2;
        }
    }

    @EventInit
    private void onTick(EventUpdate event) {
        if (jumpTicks > 0) jumpTicks--;
    }

    @EventInit
    private void onInput(EventInput event) {
        if (jumpTicks == 0) {
            event.setJump(true);
            jumpTicks = -1;
        }
    }
}
