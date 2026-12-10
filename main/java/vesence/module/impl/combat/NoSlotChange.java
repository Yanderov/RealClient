package vesence.module.impl.combat;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.network.packet.c2s.play.UpdateSelectedSlotC2SPacket;
import net.minecraft.network.packet.s2c.play.UpdateSelectedSlotS2CPacket;
import vesence.event.EventInit;
import vesence.event.impl.EventPacket;
import vesence.module.api.Category;
import vesence.module.api.IModule;
import vesence.module.api.Module;

@IModule(
        name = "No Slot Change",
        description = "Не даёт серверу принудительно менять активный слот в хотбаре",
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
