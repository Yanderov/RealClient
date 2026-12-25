package realclient.module.impl.combat;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.network.packet.c2s.play.UpdateSelectedSlotC2SPacket;
import net.minecraft.network.packet.s2c.play.UpdateSelectedSlotS2CPacket;
import realclient.event.EventInit;
import realclient.event.impl.EventPacket;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;

@IModule(
        name = "No Slot Change",
        description = "Prevents the server from force-changing the active hotbar slot",
        category = Category.COMBAT,
        bind = -1
)
@Environment(EnvType.CLIENT)
public class NoSlotChange extends Module {

    @EventInit
    public void onPacket(EventPacket event) {
        if (!event.isReceive() || !(event.getPacket() instanceof UpdateSelectedSlotS2CPacket)
                || mc.player == null || mc.player.networkHandler == null) {
            return;
        }

        mc.player.networkHandler.sendPacket(
                new UpdateSelectedSlotC2SPacket(mc.player.getInventory().getSelectedSlot()));
        event.cancel();
    }
}
