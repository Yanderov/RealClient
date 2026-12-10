package vesence.module.impl.delta;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.item.Items;
import net.minecraft.network.packet.c2s.play.PlayerInteractItemC2SPacket;
import vesence.event.EventInit;
import vesence.event.impl.EventPacket;
import vesence.event.impl.EventUpdate;
import vesence.event.player.EventInput;
import vesence.module.api.Category;
import vesence.module.api.IModule;
import vesence.module.api.Module;
import vesence.module.api.setting.impl.BooleanSetting;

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
