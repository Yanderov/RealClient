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
    // the inventory ends up desynced ("sorted weirdly, nothing can be moved").  Now the whole plan is computed on a
    // simulated copy first and then sent two clicks per tick, with a check that nothing changed in between.

    private static final int CLICKS_PER_TICK = 2;
    private static final java.util.ArrayDeque<Integer> PENDING = new java.util.ArrayDeque<>();
    private static ScreenHandler pendingHandler;
    private static int pendingSyncId = -1;
    private static boolean hookRegistered;

    public static boolean isBusy() {
        return !PENDING.isEmpty();
    }

    public static void cancel() {
        PENDING.clear();
        pendingHandler = null;
        pendingSyncId = -1;
    }

    private static void registerHook() {
        if (hookRegistered) return;
        hookRegistered = true;
        vesence.event.EventManager.register(new Object() {
            @vesence.event.EventInit
            public void onTick(vesence.event.lifecycle.ClientTickEvent event) {
                tickPending();
            }
        });
    }

    private static void tickPending() {
        if (PENDING.isEmpty()) return;
        ScreenHandler handler = handler();
        if (mc.player == null || mc.interactionManager == null || handler == null
                || handler != pendingHandler || handler.syncId != pendingSyncId
                || mc.currentScreen == null) {
            cancel();
            return;
        }
        // do not send clicks while the player walks (GuiMove would hold them back and desync the plan)
        if (mc.player.input != null && (mc.player.input.getMovementInput().x != 0.0F
                || mc.player.input.getMovementInput().y != 0.0F)) {
            return;
        }
        for (int i = 0; i < CLICKS_PER_TICK && !PENDING.isEmpty(); i++) {
            int slotId = PENDING.poll();
            mc.interactionManager.clickSlot(handler.syncId, slotId, 0, SlotActionType.PICKUP, mc.player);
        }
        if (PENDING.isEmpty()) {
            cancel();
        }
    }

    private static void sort(ScreenHandler handler, List<Slot> slots) {
        if (mc.player == null || mc.interactionManager == null || slots.isEmpty()
                || !cursorIsEmpty(handler) || isBusy()) {
            return;
        }

        Sim sim = new Sim(slots);
        sim.mergeStacks();
        sim.sortAll();
        if (sim.clicks.isEmpty()) return;

        registerHook();
        PENDING.clear();
        PENDING.addAll(sim.clicks);
        pendingHandler = handler;
        pendingSyncId = handler.syncId;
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
                    return;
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
