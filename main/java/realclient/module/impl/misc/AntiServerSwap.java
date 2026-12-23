package realclient.module.impl.misc;

import java.util.ArrayList;
import java.util.List;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.packet.s2c.play.InventoryS2CPacket;
import net.minecraft.network.packet.s2c.play.ScreenHandlerSlotUpdateS2CPacket;
import realclient.event.EventInit;
import realclient.event.impl.EventPacket;
import realclient.event.lifecycle.ClientTickEvent;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.utils.swap.NamedTaskScheduler;

/**
 * Prevents visual desyncs during scheduled swaps (ported from Dimasik's AntiServerSwap):
 * server slot updates for slots a NamedTaskScheduler swap just touched are dropped, and
 * full-content updates keep the client stacks for those slots (except count syncs).
 */
@IModule(name = "AntiServerSwap", description = "Предотвращает визуальные расхождения при свапах", category = Category.MISC, bind = -1)
@Environment(EnvType.CLIENT)
public final class AntiServerSwap extends Module {

    @Override
    public void onEnable() {
        NamedTaskScheduler.getScheduledTaskEntryList().clear();
        super.onEnable();
    }

    @EventInit
    public void onTick(ClientTickEvent event) {
        NamedTaskScheduler.getScheduledTaskEntryList().removeIf(entry -> entry.tickCooldown.hasElapsed(20));
    }

    @EventInit
    public void onPacketReceive(EventPacket event) {
        if (!event.isReceive() || mc.player == null) return;
        if (event.getPacket() instanceof ScreenHandlerSlotUpdateS2CPacket packet) {
            if (packet.getSyncId() != 0) return;
            boolean protectedSlot = false;
            for (NamedTaskScheduler.ScheduledTaskEntry entry : NamedTaskScheduler.getScheduledTaskEntryList()) {
                if (entry.count == packet.getSlot() || entry.count2 == packet.getSlot()) {
                    protectedSlot = true;
                    break;
                }
            }
            if (protectedSlot) event.cancel();
        } else if (event.getPacket() instanceof InventoryS2CPacket packet) {
            if (packet.syncId() != 0) return;
            var handler = mc.player.playerScreenHandler;
            List<ItemStack> contents = packet.contents();
            boolean anyProtected = false;
            List<Integer> protectedSlots = new ArrayList<>();
            for (NamedTaskScheduler.ScheduledTaskEntry entry : NamedTaskScheduler.getScheduledTaskEntryList()) {
                for (int i = 0; i < contents.size(); i++) {
                    if (i == entry.count || i == entry.count2) {
                        entry.tickCooldown.reset();
                        anyProtected = true;
                        protectedSlots.add(i);
                    }
                }
            }
            boolean allProtectedAir = true;
            for (int index : protectedSlots) {
                if (!contents.get(index).isOf(Items.AIR)) {
                    allProtectedAir = false;
                    break;
                }
            }
            for (int i = 0; i < contents.size() && i < handler.slots.size(); i++) {
                ItemStack serverStack = contents.get(i);
                var slot = handler.getSlot(i);
                ItemStack local = slot.getStack();
                if (ItemStack.areItemsAndComponentsEqual(serverStack, local)
                        && serverStack.getCount() != local.getCount()) {
                    local.setCount(serverStack.getCount());
                }
                if (!protectedSlots.contains(i)) {
                    slot.setStack(serverStack);
                } else if (allProtectedAir && !serverStack.isOf(Items.PLAYER_HEAD)) {
                    slot.setStack(serverStack);
                }
            }
            if (anyProtected) event.cancel();
        }
    }
}
