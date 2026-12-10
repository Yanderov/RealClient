package vesence.utils.inventory;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.component.DataComponentTypes;

@Environment(EnvType.CLIENT)
public final class InventorySorter {

    private static final MinecraftClient mc = MinecraftClient.getInstance();
    private static final Comparator<ItemStack> STACK_ORDER = Comparator
            .comparingInt(InventorySorter::category)
            .thenComparingInt(InventorySorter::subCategory)
            .thenComparing(InventorySorter::registryName)
            .thenComparing(stack -> stack.getName().getString().toLowerCase(Locale.ROOT))
            .thenComparingInt(ItemStack::getDamage);

    private InventorySorter() {
    }

    public static void sortContainer() {
        ScreenHandler handler = handler();
        int count = ContainerTransfer.containerSlotCount(handler);
        if (count <= 0 || ContainerTransfer.isBlockedContainer()) {
            return;
        }

        List<Slot> slots = new ArrayList<>(count);
        for (int i = 0; i < count && i < handler.slots.size(); i++) {
            Slot slot = handler.getSlot(i);
            if (isUsable(slot)) {
                slots.add(slot);
            }
        }
        sort(handler, slots);
    }

    public static void sortPlayerInventory() {
        ScreenHandler handler = handler();
        if (handler == null || mc.player == null || ContainerTransfer.isBlockedContainer()) {
            return;
        }

        List<Slot> slots = new ArrayList<>(36);
        for (Slot slot : handler.slots) {
            if (slot.inventory != mc.player.getInventory() || !isUsable(slot)) {
                continue;
            }

            if (slot.getIndex() < 0 || slot.getIndex() > 35) {
                continue;
            }
            slots.add(slot);
        }

        slots.sort(Comparator.comparingInt(Slot::getIndex));
        sort(handler, slots);
    }

    public static boolean canSortContainer() {
        if (isBusy()) return false;
        ScreenHandler handler = handler();
        int count = ContainerTransfer.containerSlotCount(handler);
        return count > 0
                && !ContainerTransfer.isBlockedContainer()
                && cursorIsEmpty(handler)
                && occupiedCount(handler.slots.subList(0, Math.min(count, handler.slots.size()))) > 0;
    }

    public static boolean canSortPlayerInventory() {
        if (isBusy()) return false;
        ScreenHandler handler = handler();
        if (handler == null || mc.player == null || ContainerTransfer.isBlockedContainer()
                || !cursorIsEmpty(handler)) {
            return false;
        }
        for (Slot slot : handler.slots) {
            if (slot.inventory == mc.player.getInventory()
                    && slot.getIndex() >= 0 && slot.getIndex() <= 35
                    && slot.hasStack()) {
                return true;
            }
        }
        return false;
    }

    // --- paced sorting -------------------------------------------------------------------------------------------
    // The sort used to fire dozens of click packets in a single tick; anti-cheats (ReallyWorld/Grim) roll that back and
    // the inventory ends up desynced ("sorted weirdly, nothing can be moved"). The old fix queued a whole simulated
    // click plan and fired it blindly — one rejected click (lag, profiled heads, potion contents) desynced the plan,
    // the cursor ended up holding a stack and sorting stayed stuck forever. Now only ONE move (2-3 clicks) is queued
    // at a time from the CURRENT real stacks, executed paced, then the target layout is recomputed from scratch.
    // A failed/rejected move simply gets retried (with a per-index attempt cap), and an unexpected cursor stack is
    // put back before continuing — the sort always recovers instead of wedging.

    private static final int CLICKS_PER_TICK = 2;
    private static final int MAX_ATTEMPTS = 8;
    private static final java.util.ArrayDeque<Integer> MOVE_QUEUE = new java.util.ArrayDeque<>();
    private static final java.util.Map<Integer, Integer> ATTEMPTS = new java.util.HashMap<>();
    private static final java.util.Set<Integer> SKIPPED = new java.util.HashSet<>();
    private static List<Slot> sortSlots;
    private static ScreenHandler pendingHandler;
    private static int pendingSyncId = -1;
    private static int pickupSlotId = -1;
    private static boolean sortActive;
    private static boolean hookRegistered;

    public static boolean isBusy() {
        return sortActive || !MOVE_QUEUE.isEmpty();
    }

    public static void cancel() {
        MOVE_QUEUE.clear();
        ATTEMPTS.clear();
        SKIPPED.clear();
        sortSlots = null;
        pendingHandler = null;
        pendingSyncId = -1;
        pickupSlotId = -1;
        sortActive = false;
    }

    private static void registerHook() {
        if (hookRegistered) return;
        hookRegistered = true;
        vesence.event.EventManager.register(new Object() {
            @vesence.event.EventInit
            public void onTick(vesence.event.lifecycle.ClientTickEvent event) {
                tickSort();
            }
        });
    }

    private static void tickSort() {
        if (!sortActive && MOVE_QUEUE.isEmpty()) return;
        ScreenHandler handler = handler();
        if (mc.player == null || mc.interactionManager == null || handler == null
                || handler != pendingHandler || handler.syncId != pendingSyncId
                || mc.currentScreen == null || sortSlots == null) {
            cancel();
            return;
        }
        // do not send clicks while the player walks (GuiMove would hold them back and desync the move)
        if (mc.player.input != null && (mc.player.input.getMovementInput().x != 0.0F
                || mc.player.input.getMovementInput().y != 0.0F)) {
            return;
        }

        if (!MOVE_QUEUE.isEmpty()) {
            for (int i = 0; i < CLICKS_PER_TICK && !MOVE_QUEUE.isEmpty(); i++) {
                int slotId = MOVE_QUEUE.poll();
                mc.interactionManager.clickSlot(handler.syncId, slotId, 0, SlotActionType.PICKUP, mc.player);
            }
            return;
        }

        // Between moves: an unexpected cursor stack (rejected click mid-move, cancelled move)
        // goes back to the slot it came from before anything else happens.
        if (!handler.getCursorStack().isEmpty()) {
            int back = pickupSlotId >= 0 ? pickupSlotId : firstEmptySlotId(handler);
            pickupSlotId = -1;
            if (back >= 0) MOVE_QUEUE.add(back);
            return;
        }
        pickupSlotId = -1;

        ItemStack[] target = targetLayout();
        int destination = firstMismatch(target);
        if (destination < 0) {
            cancel();
            return;
        }
        queueMove(handler, destination, target[destination]);
    }

    private static int firstEmptySlotId(ScreenHandler handler) {
        for (Slot slot : sortSlots) {
            if (slot.getStack().isEmpty()) return slot.id;
        }
        return sortSlots.isEmpty() ? -1 : sortSlots.get(0).id;
    }

    /** The merged+sorted arrangement the real stacks should end up in, simulated on copies. */
    private static ItemStack[] targetLayout() {
        Sim sim = new Sim(sortSlots);
        sim.mergeStacks();
        sim.sortAll();
        return sim.stacks;
    }

    private static boolean equalStacks(ItemStack a, ItemStack b) {
        if (a.isEmpty() || b.isEmpty()) return a.isEmpty() && b.isEmpty();
        return a.getCount() == b.getCount() && ItemStack.areItemsAndComponentsEqual(a, b);
    }

    private static int firstMismatch(ItemStack[] target) {
        for (int i = 0; i < target.length; i++) {
            if (SKIPPED.contains(i)) continue;
            if (!equalStacks(sortSlots.get(i).getStack(), target[i])) return i;
        }
        return -1;
    }

    private static void queueMove(ScreenHandler handler, int destination, ItemStack wanted) {
        if (ATTEMPTS.merge(destination, 1, Integer::sum) > MAX_ATTEMPTS) {
            SKIPPED.add(destination);
            return;
        }
        int source = -1;
        for (int i = 0; i < sortSlots.size(); i++) {
            if (i == destination) continue;
            ItemStack stack = sortSlots.get(i).getStack();
            if (!stack.isEmpty() && ItemStack.areItemsAndComponentsEqual(stack, wanted)) {
                source = i;
                break;
            }
        }
        if (source < 0) {
            SKIPPED.add(destination);
            return;
        }
        Slot destSlot = sortSlots.get(destination);
        Slot sourceSlot = sortSlots.get(source);
        pickupSlotId = sourceSlot.id;
        if (destSlot.getStack().isEmpty()) {
            MOVE_QUEUE.add(sourceSlot.id);
            MOVE_QUEUE.add(destSlot.id);
        } else if (ItemStack.areItemsAndComponentsEqual(destSlot.getStack(), sourceSlot.getStack())) {
            MOVE_QUEUE.add(sourceSlot.id);
            MOVE_QUEUE.add(destSlot.id);
            // Leftovers stay on the cursor; the between-moves recovery puts them back
            // to the source slot, and the next recompute merges again if needed.
            pickupSlotId = sourceSlot.id;
        } else {
            MOVE_QUEUE.add(destSlot.id);
            MOVE_QUEUE.add(sourceSlot.id);
            MOVE_QUEUE.add(destSlot.id);
        }
    }

    private static void sort(ScreenHandler handler, List<Slot> slots) {
        if (mc.player == null || mc.interactionManager == null || slots.isEmpty()
                || !cursorIsEmpty(handler) || isBusy()) {
            return;
        }
        registerHook();
        cancel();
        sortSlots = new ArrayList<>(slots);
        pendingHandler = handler;
        pendingSyncId = handler.syncId;
        sortActive = true;
    }

    /** Plays the sorting algorithm on copies of the stacks and records which slots have to be clicked. */
    private static final class Sim {
        final List<Slot> slots;
        final ItemStack[] stacks;
        ItemStack cursor = ItemStack.EMPTY;
        final List<Integer> clicks = new ArrayList<>();

        Sim(List<Slot> slots) {
            this.slots = slots;
            this.stacks = new ItemStack[slots.size()];
            for (int i = 0; i < stacks.length; i++) stacks[i] = slots.get(i).getStack().copy();
        }

        /** Left click (PICKUP) on slot i, like the vanilla handler does it. */
        void click(int i) {
            clicks.add(slots.get(i).id);
            ItemStack slot = stacks[i];
            if (cursor.isEmpty()) {
                cursor = slot;
                stacks[i] = ItemStack.EMPTY;
            } else if (slot.isEmpty()) {
                stacks[i] = cursor;
                cursor = ItemStack.EMPTY;
            } else if (ItemStack.areItemsAndComponentsEqual(slot, cursor)) {
                int move = Math.min(cursor.getCount(), slot.getMaxCount() - slot.getCount());
                slot.increment(move);
                cursor.decrement(move);
                if (cursor.isEmpty()) cursor = ItemStack.EMPTY;
            } else {
                stacks[i] = cursor;
                cursor = slot;
            }
        }

        void mergeStacks() {
            for (int target = 0; target < stacks.length; target++) {
                ItemStack targetStack = stacks[target];
                if (targetStack.isEmpty() || targetStack.getMaxCount() <= 1) continue;
                for (int source = target + 1;
                     source < stacks.length && stacks[target].getCount() < stacks[target].getMaxCount();
                     source++) {
                    ItemStack sourceStack = stacks[source];
                    if (sourceStack.isEmpty()
                            || !ItemStack.areItemsAndComponentsEqual(stacks[target], sourceStack)) continue;
                    click(source);
                    click(target);
                    if (!cursor.isEmpty()) click(source);
                }
            }
        }

        int best(int from) {
            int best = -1;
            for (int i = from; i < stacks.length; i++) {
                if (stacks[i].isEmpty()) continue;
                if (best < 0 || STACK_ORDER.compare(stacks[i], stacks[best]) < 0) best = i;
            }
            return best;
        }

        void sortAll() {
            for (int destination = 0; destination < stacks.length; destination++) {
                int best = best(destination);
                if (best < 0) break;
                if (best == destination) continue;
                if (stacks[destination].isEmpty()) {
                    click(best);
                    click(destination);
                } else {
                    click(destination);
                    click(best);
                    click(destination);
                }
                if (!cursor.isEmpty()) {
                    click(best);
                    // Keep sorting the rest instead of aborting the whole layout here.
                }
            }
        }
    }

    private static int bestSlot(List<Slot> slots, int from) {
        int best = -1;
        for (int i = from; i < slots.size(); i++) {
            ItemStack candidate = slots.get(i).getStack();
            if (candidate.isEmpty()) {
                continue;
            }
            if (best < 0 || STACK_ORDER.compare(candidate, slots.get(best).getStack()) < 0) {
                best = i;
            }
        }
        return best;
    }

    private static int category(ItemStack stack) {
        String id = registryName(stack);
        if (stack.isIn(ItemTags.SWORDS) || stack.isIn(ItemTags.AXES)
                || stack.isIn(ItemTags.SPEARS) || containsAny(id,
                "bow", "crossbow", "trident", "mace", "shield")) {
            return 0;
        }
        if (stack.isIn(ItemTags.PICKAXES) || stack.isIn(ItemTags.SHOVELS)
                || stack.isIn(ItemTags.HOES) || containsAny(id,
                "fishing_rod", "shears", "flint_and_steel", "brush")) {
            return 1;
        }
        if (isArmor(stack, id)) {
            return 2;
        }
        if (stack.isIn(ItemTags.ARROWS) || containsAny(id,
                "totem_of_undying", "ender_pearl", "firework_rocket", "wind_charge")) {
            return 3;
        }
        if (stack.contains(DataComponentTypes.FOOD)) {
            return 4;
        }
        if (containsAny(id, "potion", "experience_bottle")) {
            return 5;
        }
        if (stack.getItem() instanceof BlockItem) {
            return 6;
        }
        if (isResource(id)) {
            return 7;
        }
        return 8;
    }

    private static int subCategory(ItemStack stack) {
        String id = registryName(stack);
        if (category(stack) == 2) {
            if (stack.isIn(ItemTags.HEAD_ARMOR)) return 0;
            if (stack.isIn(ItemTags.CHEST_ARMOR) || id.endsWith("elytra")) return 1;
            if (stack.isIn(ItemTags.LEG_ARMOR)) return 2;
            if (stack.isIn(ItemTags.FOOT_ARMOR)) return 3;
        }
        if (category(stack) == 0) {
            if (stack.isIn(ItemTags.SWORDS)) return 0;
            if (stack.isIn(ItemTags.AXES)) return 1;
            if (stack.isIn(ItemTags.SPEARS) || id.contains("trident")) return 2;
            if (id.contains("bow")) return 3;
        }
        return 0;
    }

    private static boolean isArmor(ItemStack stack, String id) {
        return stack.isIn(ItemTags.HEAD_ARMOR)
                || stack.isIn(ItemTags.CHEST_ARMOR)
                || stack.isIn(ItemTags.LEG_ARMOR)
                || stack.isIn(ItemTags.FOOT_ARMOR)
                || id.endsWith("elytra");
    }

    private static boolean isResource(String id) {
        return containsAny(id,
                "ingot", "nugget", "diamond", "emerald", "coal", "charcoal",
                "redstone", "lapis", "quartz", "amethyst", "raw_", "scrap",
                "shard", "crystal", "dust", "fragment", "prismarine",
                "blaze_rod", "blaze_powder", "bone", "string", "leather",
                "paper", "book", "stick");
    }

    private static boolean containsAny(String value, String... needles) {
        for (String needle : needles) {
            if (value.contains(needle)) {
                return true;
            }
        }
        return false;
    }

    private static String registryName(ItemStack stack) {
        return Registries.ITEM.getId(stack.getItem()).toString();
    }

    private static boolean isUsable(Slot slot) {
        return slot != null && slot.isEnabled();
    }

    private static int occupiedCount(List<Slot> slots) {
        int count = 0;
        for (Slot slot : slots) {
            if (slot.hasStack()) {
                count++;
            }
        }
        return count;
    }

    private static boolean cursorIsEmpty(ScreenHandler handler) {
        return handler != null && handler.getCursorStack().isEmpty();
    }

    private static void click(ScreenHandler handler, Slot slot) {
        mc.interactionManager.clickSlot(
                handler.syncId,
                slot.id,
                0,
                SlotActionType.PICKUP,
                mc.player
        );
    }

    private static ScreenHandler handler() {
        return mc.player == null ? null : mc.player.currentScreenHandler;
    }
}
