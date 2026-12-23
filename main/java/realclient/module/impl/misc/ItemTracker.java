package realclient.module.impl.misc;

import java.util.HashMap;
import java.util.Map;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.block.ShulkerBoxBlock;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.ContainerComponent;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemStack;
import net.minecraft.network.packet.s2c.play.ItemPickupAnimationS2CPacket;
import net.minecraft.network.packet.s2c.play.ScreenHandlerSlotUpdateS2CPacket;
import net.minecraft.registry.Registries;
import net.minecraft.text.HoverEvent;
import net.minecraft.text.MutableText;
import net.minecraft.text.Style;
import net.minecraft.text.Text;
import realclient.event.EventInit;
import realclient.event.impl.EventPacket;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.utils.notifications.Notifications;

@IModule(name = "Item Tracker", description = "Кто подобрал предметы", category = Category.MISC, bind = -1)
@Environment(EnvType.CLIENT)
public final class ItemTracker extends Module {
    public final BooleanSetting outputChat = new BooleanSetting("Чат", true);
    public final BooleanSetting ignoreSelf = new BooleanSetting("Игнорировать себя", false);
    public final realclient.module.api.setting.impl.ModeSetting filter = new realclient.module.api.setting.impl.ModeSetting(
            "Какие предметы", "Ценные", "Именные", "Ценные", "Все");
    public final BooleanSetting trackShulkers = new BooleanSetting("Шалкера", true);
    private final Map<Integer, Map<String, Integer>> shulkerContents = new HashMap<>();

    public ItemTracker() {
        addSettings(filter, outputChat, ignoreSelf, trackShulkers);
    }

    @Override
    public void onEnable() {
        super.onEnable();
        initializeShulkerStates();
    }

    @Override
    public void onDisable() {
        shulkerContents.clear();
        super.onDisable();
    }

    @EventInit
    public void onPacket(EventPacket event) {
        if (!event.isReceive() || mc.player == null || mc.world == null) return;
        if (event.getPacket() instanceof ItemPickupAnimationS2CPacket packet) {
            Entity collector = mc.world.getEntityById(packet.getCollectorEntityId());
            Entity picked = mc.world.getEntityById(packet.getEntityId());
            if (collector instanceof LivingEntity living && picked instanceof ItemEntity itemEntity) {
                // the packet arrives on the network thread: copy what is needed and report on the game thread
                ItemStack stack = itemEntity.getStack().copy();
                String name = living.getName().getString();
                boolean self = living == mc.player;
                int amount = packet.getStackAmount();
                mc.execute(() -> onItemPickup(name, self, stack, amount));
            }
        } else if (trackShulkers.get() && event.getPacket() instanceof ScreenHandlerSlotUpdateS2CPacket packet) {
            if (packet.getSyncId() == 0) onShulkerSlotUpdate(packet.getSlot(), packet.getStack());
        }
    }

    private void initializeShulkerStates() {
        shulkerContents.clear();
        if (mc.player == null || !trackShulkers.get()) return;
        for (int slot = 0; slot < mc.player.getInventory().size(); slot++) {
            ItemStack stack = mc.player.getInventory().getStack(slot);
            if (isShulker(stack)) shulkerContents.put(slot, extractShulkerContents(stack));
        }
    }

    private void onItemPickup(String collectorName, boolean self, ItemStack stack, int amount) {
        if (!enable || stack.isEmpty() || !matches(stack)) return;
        if (ignoreSelf.get() && self) return;
        report(collectorName, stack, Math.max(1, amount), false);
    }

    /** Named items, valuable ones (enchanted, totems, elytra, netherite, golden apples, shulkers) or everything. */
    private boolean matches(ItemStack stack) {
        if (filter.is("Все")) return true;
        if (stack.contains(DataComponentTypes.CUSTOM_NAME)) return true;
        if (filter.is("Именные")) return false;
        String id = Registries.ITEM.getId(stack.getItem()).getPath();
        return stack.hasGlint()
                || id.contains("netherite") || id.contains("totem") || id.contains("elytra")
                || id.contains("golden_apple") || id.endsWith("shulker_box") || id.equals("end_crystal")
                || id.equals("ender_pearl") || id.equals("wind_charge") || id.equals("mace") || id.equals("trident");
    }

    private void onShulkerSlotUpdate(int slot, ItemStack stack) {
        if (!isShulker(stack)) {
            shulkerContents.remove(slot);
            return;
        }
        Map<String, Integer> current = extractShulkerContents(stack);
        Map<String, Integer> previous = shulkerContents.put(slot, current);
        if (previous == null) return;
        for (Map.Entry<String, Integer> entry : current.entrySet()) {
            int added = entry.getValue() - previous.getOrDefault(entry.getKey(), 0);
            if (added > 0) {
                ItemStack item = findTrackedItem(stack, entry.getKey());
                if (!item.isEmpty() && item.contains(DataComponentTypes.CUSTOM_NAME)) report(mc.player.getName().getString(), item, added, true);
            }
        }
    }

    private void report(String playerName, ItemStack stack, int amount, boolean shulker) {
        if (!mc.isOnThread()) {
            mc.execute(() -> report(playerName, stack, amount, shulker));
            return;
        }
        String prefix = shulker ? "(Шалкер) " : "";
        String text = prefix + playerName + " подобрал " + stack.getName().getString() + (amount > 1 ? " x" + amount : "");
        if (outputChat.get() && mc.inGameHud != null) {
            MutableText message = Text.empty()
                    .append(realclient.utils.chat.ClientChat.theme(prefix + playerName))
                    .append(realclient.utils.chat.ClientChat.muted(" picked up "))
                    .append(stack.getName().copy())
                    .append(amount > 1 ? realclient.utils.chat.ClientChat.theme(" ×" + amount) : Text.empty());
            message.setStyle(Style.EMPTY.withHoverEvent(new HoverEvent.ShowItem(stack.copy())));
            realclient.utils.chat.ClientChat.entry("Items", realclient.utils.chat.ClientChat.Icon.ITEM, message);
        }
        Notifications.add(stack.copy(), text, 3.0);
    }

    private static boolean isShulker(ItemStack stack) {
        return !stack.isEmpty() && stack.getItem() instanceof BlockItem blockItem && blockItem.getBlock() instanceof ShulkerBoxBlock;
    }

    private static Map<String, Integer> extractShulkerContents(ItemStack shulker) {
        Map<String, Integer> contents = new HashMap<>();
        ContainerComponent container = shulker.get(DataComponentTypes.CONTAINER);
        if (container == null) return contents;
        for (ItemStack item : container.iterateNonEmpty()) {
            String key = trackedKey(item);
            contents.merge(key, item.getCount(), Integer::sum);
        }
        return contents;
    }

    private static ItemStack findTrackedItem(ItemStack shulker, String key) {
        ContainerComponent container = shulker.get(DataComponentTypes.CONTAINER);
        if (container == null) return ItemStack.EMPTY;
        for (ItemStack item : container.iterateNonEmpty()) if (trackedKey(item).equals(key)) return item.copy();
        return ItemStack.EMPTY;
    }

    private static String trackedKey(ItemStack stack) {
        String name = stack.contains(DataComponentTypes.CUSTOM_NAME) ? stack.getName().getString() : "";
        return Registries.ITEM.getId(stack.getItem()) + "|" + name;
    }
}
