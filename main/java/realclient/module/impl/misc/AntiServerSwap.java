package realclient.module.impl.misc;

import java.util.ArrayList;
import java.util.List;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.item.ItemStack;
import net.minecraft.network.packet.s2c.play.InventoryS2CPacket;
import net.minecraft.network.packet.s2c.play.ScreenHandlerSlotUpdateS2CPacket;
import realclient.event.EventInit;
import realclient.event.impl.EventPacket;
import realclient.event.impl.EventUpdate;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.utils.swap.NamedTaskScheduler;

/**
 * Порт AntiServerSwap из Dimasik (Mojang -> Yarn), логика verbatim.
 *
 * ОТКЛОНЕНИЯ:
 * - UiWidget.Entry заменён на NamedTaskScheduler.ScheduledTaskEntry (наш аналог свипа:
 *   getTotal()->count (слот инвентаря), readCount()->count2 (хотбар-кнопка/оффхенд),
 *   AnchorScannerState(20 тиков) -> tickCooldown.hasElapsed(20)).
 * - OffhandRestoreTracker/NoSlow.isCountValid: у нас нет эквивалентов с этой семантикой;
 *   проверки заменены на false (слоты не исключаются из защиты).
 * - InventoryS2CPacket.revision()/stateId отсутствует в Yarn — используется syncId,
 *   а setItem(j, revision, stack) заменён на slot.setStack(stack) (revision не нужна,
 *   мы и так перехватываем пакет целиком).
 * - Сравнение isSameItemSameComponents -> areItemsAndComponentsEqual.
 */
@IModule(name = "AntiServerSwap", description = "Эксперементальная функция для предотврашения визуальных несоответсвий между сервером и клиентом", category = Category.MISC, bind = -1)
@Environment(EnvType.CLIENT)
public final class AntiServerSwap extends Module {

    @Override
    public void onEnable() {
        NamedTaskScheduler.getScheduledTaskEntryList().clear();
        super.onEnable();
    }

    @Override
    public void onDisable() {
        NamedTaskScheduler.getScheduledTaskEntryList().clear();
        super.onDisable();
    }

    @EventInit
    public void onUpdate(EventUpdate event) {
        NamedTaskScheduler.getScheduledTaskEntryList().removeIf(entry -> entry.tickCooldown.hasElapsed(20));
    }

    private boolean isStackValid(ItemStack stack, ItemStack otherStack) {
        return stack.isEmpty() || ItemStack.areItemsAndComponentsEqual(stack, otherStack);
    }

    private boolean isCountValid(int slot) {
        return false;
    }

    @EventInit
    public void onPacketReceive(EventPacket event) {
        if (event.isCancelled() || !event.isReceive() || mc.player == null) return;
        if (event.getPacket() instanceof ScreenHandlerSlotUpdateS2CPacket packet) {
            if (packet.getSyncId() != 0 || isCountValid(packet.getSlot())) return;
            if (packet.getSlot() < 0 || packet.getSlot() >= mc.player.playerScreenHandler.slots.size()) return;
            if (isStackValid(packet.getStack(), mc.player.playerScreenHandler.getSlot(packet.getSlot()).getStack())) return;
            boolean flag = false;
            for (NamedTaskScheduler.ScheduledTaskEntry entry : NamedTaskScheduler.getScheduledTaskEntryList()) {
                if (entry.count == packet.getSlot() || entry.count2 == packet.getSlot()) {
                    flag = true;
                    break;
                }
            }
            if (flag) event.cancel();
        } else if (event.getPacket() instanceof InventoryS2CPacket packet) {
            if (packet.syncId() != 0) return;
            List<ItemStack> contents = packet.contents();
            boolean anyProtected = false;
            List<Integer> protectedSlots = new ArrayList<>();
            for (NamedTaskScheduler.ScheduledTaskEntry entry : NamedTaskScheduler.getScheduledTaskEntryList()) {
                for (int i = 0; i < contents.size(); i++) {
                    if ((i == entry.count || i == entry.count2) && !isCountValid(i)) {
                        entry.tickCooldown.reset();
                        anyProtected = true;
                        protectedSlots.add(i);
                    }
                }
            }
            for (int j = 0; j < contents.size() && j < mc.player.playerScreenHandler.slots.size(); j++) {
                ItemStack serverStack = contents.get(j);
                ItemStack local = mc.player.playerScreenHandler.getSlot(j).getStack();
                if (!protectedSlots.contains(j) || isStackValid(serverStack, local)) {
                    mc.player.playerScreenHandler.getSlot(j).setStack(serverStack);
                }
            }
            if (anyProtected) event.cancel();
        }
    }
}
