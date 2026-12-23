package realclient.module.impl.delta.assistant;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.network.packet.c2s.play.CloseHandledScreenC2SPacket;
import net.minecraft.screen.slot.SlotActionType;
import realclient.event.EventInit;
import realclient.event.impl.EventUpdate;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Direct port of Delta's FIFO InventoryHandler. */
@Environment(EnvType.CLIENT)
public final class DeltaInventoryHandler {
    public static final DeltaInventoryHandler INSTANCE = new DeltaInventoryHandler();

    private final List<Task> tasks = new ArrayList<>();

    private DeltaInventoryHandler() {}

    public List<Task> tasks() {
        return tasks;
    }

    @EventInit
    public void onUpdate(EventUpdate event) {
        if (tasks.isEmpty()) return;

        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || mc.interactionManager == null || mc.player.networkHandler == null) {
            tasks.clear();
            return;
        }

        Task task = tasks.getFirst();
        DeltaStopHandler stopHandler = DeltaStopHandler.INSTANCE;
        if (stopHandler.ticks() >= task.bypass()) return;

        int from = normalize(task.from());
        int to = task.raw() ? task.to() : normalize(task.to());
        if (mc.player.playerScreenHandler.getSlot(from).getStack().contains(DataComponentTypes.BUNDLE_CONTENTS)) {
            mc.interactionManager.clickSlot(mc.player.playerScreenHandler.syncId,
                    from, 1, SlotActionType.PICKUP, mc.player);
            mc.interactionManager.clickSlot(mc.player.playerScreenHandler.syncId,
                    to, 0, SlotActionType.PICKUP, mc.player);
            if (!mc.player.playerScreenHandler.getCursorStack().isEmpty()) {
                mc.interactionManager.clickSlot(mc.player.playerScreenHandler.syncId,
                        from, 0, SlotActionType.PICKUP, mc.player);
            }
        } else {
            int swapButton = swapButton(task.to(), to);
            if (swapButton != -1) {
                mc.interactionManager.clickSlot(mc.player.playerScreenHandler.syncId,
                        from, swapButton, SlotActionType.SWAP, mc.player);
            } else {
                int reverseSwapButton = swapButton(task.from(), from);
                if (reverseSwapButton != -1) {
                    mc.interactionManager.clickSlot(mc.player.playerScreenHandler.syncId,
                            to, reverseSwapButton, SlotActionType.SWAP, mc.player);
                } else if (from != to) {
                    mc.interactionManager.clickSlot(mc.player.playerScreenHandler.syncId,
                            from, 0, SlotActionType.SWAP, mc.player);
                    mc.interactionManager.clickSlot(mc.player.playerScreenHandler.syncId,
                            to, 0, SlotActionType.SWAP, mc.player);
                    mc.interactionManager.clickSlot(mc.player.playerScreenHandler.syncId,
                            from, 0, SlotActionType.SWAP, mc.player);
                }
            }
        }

        mc.player.networkHandler.sendPacket(
                new CloseHandledScreenC2SPacket(mc.player.currentScreenHandler.syncId));
        tasks.remove(task);
        if (!tasks.isEmpty()) stopHandler.stopFor(tasks.getFirst().bypass());
    }

    public void move(int fromSlot, int toSlot, int bypass) {
        enqueue(new Task(fromSlot, toSlot, bypass, false));
    }

    public void moveToArmor(int fromSlot, int armorSlot, int bypass) {
        enqueue(new Task(fromSlot, 5 + armorSlot, bypass, true));
    }

    public void move(Item item, int toSlot, int bypass) {
        int slot = findItem(item);
        if (slot != -1) enqueue(new Task(slot, toSlot, bypass, false));
    }

    public void move(ItemStack stack, int toSlot, int bypass) {
        int slot = findStack(stack);
        if (slot != -1) enqueue(new Task(slot, toSlot, bypass, false));
    }

    private void enqueue(Task task) {
        if (task.from() == -1 || task.to() == -1) return;
        if (tasks.isEmpty() && task.bypass() > 0) DeltaStopHandler.INSTANCE.stopFor(task.bypass());
        tasks.add(task);
    }

    private static int normalize(int slot) {
        return slot < 0 || slot > 8 ? slot : slot + 36;
    }

    private static int swapButton(int original, int normalized) {
        if (original == 40 || original == 45 || normalized == 45) return 40;
        if (normalized < 36 || normalized > 44) return -1;
        return normalized - 36;
    }

    private static int findItem(Item item) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null) return -1;
        for (int i = 0; i < 36; i++) {
            ItemStack stack = mc.player.getInventory().getStack(i);
            if (!stack.isEmpty() && stack.isOf(item)) return i;
        }
        return -1;
    }

    private static int findStack(ItemStack target) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || target == null || target.isEmpty()) return -1;
        for (int i = 0; i < 36; i++) {
            ItemStack candidate = mc.player.getInventory().getStack(i);
            if (!candidate.isEmpty()
                    && candidate.isOf(target.getItem())
                    && Objects.equals(candidate.get(DataComponentTypes.ATTRIBUTE_MODIFIERS),
                    target.get(DataComponentTypes.ATTRIBUTE_MODIFIERS))) {
                return i;
            }
        }
        return -1;
    }

    public record Task(int from, int to, int bypass, boolean raw) {}
}
