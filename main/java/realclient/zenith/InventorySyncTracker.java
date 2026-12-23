package realclient.zenith;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.s2c.play.InventoryS2CPacket;
import net.minecraft.network.packet.s2c.play.ScreenHandlerSlotUpdateS2CPacket;
import net.minecraft.network.packet.s2c.play.SetPlayerInventoryS2CPacket;
import net.minecraft.util.Hand;

public final class InventorySyncTracker implements MinecraftAccess {
    private static final int VALUE_INTEGER_MIN_VALUE = Integer.MIN_VALUE;
    private final Map<Long, InventorySyncTracker.PendingSlot> pendingSlotByValue = new HashMap<>();
    private final Queue<Integer> concurrentLinkedQueue = new ConcurrentLinkedQueue<>();

    public static int getSelectedSlot(Hand mainHand) {
        return mainHand == Hand.OFF_HAND ? 40 : mc.player.getInventory().getSelectedSlot();
    }

    public void handleValue2(long longValue, int selectedSlot, Item item, int value) {
        if (mc.player != null && !mc.player.isCreative()) {
            InventorySyncTracker.PendingSlot pendingSlot = this.pendingSlotByValue.put(longValue, new InventorySyncTracker.PendingSlot(selectedSlot, item, value));
            if (pendingSlot != null) {
                this.updateInventory(pendingSlot);
            }
        }
    }

    public void run(long longValue) {
        this.pendingSlotByValue.remove(longValue);
    }

    public void handleValue3(long longValue) {
        InventorySyncTracker.PendingSlot pendingSlot = this.pendingSlotByValue.remove(longValue);
        if (pendingSlot != null) {
            this.updateInventory(pendingSlot);
        }
    }

    public void updateSyncId(Packet<?> packet) {
        if (packet instanceof ScreenHandlerSlotUpdateS2CPacket var2) {
            if (var2.getSyncId() == 0) {
                int value = computeValue(var2.getSlot());
                if (value >= 0) {
                    this.concurrentLinkedQueue.add(value);
                }
            } else if (var2.getSyncId() == -2) {
                this.concurrentLinkedQueue.add(var2.getSlot());
            }
        } else if (packet instanceof SetPlayerInventoryS2CPacket var3) {
            this.concurrentLinkedQueue.add(var3.slot());
        } else if (packet instanceof InventoryS2CPacket var4 && var4.syncId() == 0) {
            this.concurrentLinkedQueue.add(Integer.MIN_VALUE);
        }
    }

    public void handleValue(int value) {
        Integer value2;
        while ((value2 = this.concurrentLinkedQueue.poll()) != null) {
            if (value2 == Integer.MIN_VALUE) {
                this.pendingSlotByValue.clear();
            } else {
                int value3 = value2;
                this.pendingSlotByValue.values().removeIf(pendingSlot -> pendingSlot.slot() == value3);
            }
        }

        java.util.Iterator<realclient.zenith.InventorySyncTracker.PendingSlot> pendingSlots = this.pendingSlotByValue.values().iterator();

        while (pendingSlots.hasNext()) {
            InventorySyncTracker.PendingSlot pendingSlot2 = (InventorySyncTracker.PendingSlot)pendingSlots.next();
            if (pendingSlot2.expires() < value) {
                pendingSlots.remove();
                this.updateInventory(pendingSlot2);
            }
        }
    }

    public void clear() {
        this.pendingSlotByValue.clear();
        this.concurrentLinkedQueue.clear();
    }

    private void updateInventory(InventorySyncTracker.PendingSlot pendingSlot) {
        if (mc.player != null) {
            PlayerInventory inventory = mc.player.getInventory();
            ItemStack stack = inventory.getStack(pendingSlot.slot());
            if (stack.isEmpty()) {
                inventory.setStack(pendingSlot.slot(), new ItemStack(pendingSlot.item()));
            } else if (stack.isOf(pendingSlot.item()) && stack.getCount() < stack.getMaxCount()) {
                stack.increment(1);
            }
        }
    }

    private static int computeValue(int slot) {
        if (slot >= 36 && slot <= 44) {
            return slot - 36;
        } else if (slot >= 9 && slot <= 35) {
            return slot;
        } else {
            return slot == 45 ? 40 : -1;
        }
    }

    private record PendingSlot(int slot, Item item, int expires) {
    }
}
