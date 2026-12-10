package vesence.module.impl.combat;

import java.util.Locale;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.screen.slot.SlotActionType;
import vesence.event.EventInit;
import vesence.event.impl.EventUpdate;
import vesence.module.api.Category;
import vesence.module.api.IModule;
import vesence.module.api.Module;
import vesence.module.api.setting.Setting;
import vesence.module.api.setting.impl.BindSettings;
import vesence.module.api.setting.impl.BooleanSetting;
import vesence.module.api.setting.impl.ModeSetting;
import vesence.utils.combat.ServerActionCoordinator;
import vesence.utils.chat.ClientChat;

/** Swaps between the two selected helmet/cosmetic types from the Phobia HeadSwap feature. */
@IModule(name = "HeadSwap", description = "Быстро меняет выбранные предметы на голове", category = Category.COMBAT, bind = -1)
@Environment(EnvType.CLIENT)
public final class HeadSwap extends Module {
    private final BindSettings swapKey = new BindSettings("Клавиша свапа", -1);
    private final ModeSetting firstHelmet = new ModeSetting("Первый предмет", "Сфера", "Сфера", "Шлем", "Голова Джека", "Супермен", "Голова");
    private final ModeSetting secondHelmet = new ModeSetting("Второй предмет", "Шлем", "Сфера", "Шлем", "Голова Джека", "Супермен", "Голова");
    private final ModeSetting swapMode = new ModeSetting("Тип свапа", "Обычный", "Обычный", "Обход");
    private final BooleanSetting notifications = new BooleanSetting("Уведомление", true);
    private boolean wasDown;

    public HeadSwap() {
        addSettings(new Setting[]{swapKey, firstHelmet, secondHelmet, swapMode, notifications});
    }

    @EventInit
    public void onUpdate(EventUpdate event) {
        if (mc.player == null || mc.interactionManager == null) {
            wasDown = false;
            return;
        }
        boolean down = swapKey.isPressed();
        if (down && !wasDown && mc.currentScreen == null) swap();
        wasDown = down;
    }

    private void swap() {
        if (ServerActionCoordinator.isCombatBlocked()
                || AutoTotem.INSTANCE != null && AutoTotem.INSTANCE.shouldPrioritizeInventorySwap()) {
            return;
        }
        var player = mc.player;
        var handler = player.playerScreenHandler;
        if (!handler.getCursorStack().isEmpty()) return;

        ItemStack equipped = handler.slots.get(5).getStack();
        String wanted = matches(equipped, firstHelmet.get()) ? secondHelmet.get() : firstHelmet.get();
        int source = find(wanted);
        if (source < 0 && !equipped.isEmpty()) source = find(matches(equipped, firstHelmet.get()) ? firstHelmet.get() : secondHelmet.get());
        if (source < 0) {
            if (notifications.get()) ClientChat.info("HeadSwap", "Selected head item not found");
            return;
        }

        if (swapMode.is("Обычный") && source >= 36 && source <= 44) {
            mc.interactionManager.clickSlot(handler.syncId, 5, source - 36, SlotActionType.SWAP, player);
        } else {
            mc.interactionManager.clickSlot(handler.syncId, source, 0, SlotActionType.PICKUP, player);
            mc.interactionManager.clickSlot(handler.syncId, 5, 0, SlotActionType.PICKUP, player);
            mc.interactionManager.clickSlot(handler.syncId, source, 0, SlotActionType.PICKUP, player);
        }
        if (notifications.get()) ClientChat.info("HeadSwap", "Head item replaced");
    }

    private int find(String type) {
        var slots = mc.player.playerScreenHandler.slots;
        for (int slot = 9; slot <= 44; slot++) {
            ItemStack stack = slots.get(slot).getStack();
            if (matches(stack, type)) return slot;
        }
        return -1;
    }

    private static boolean matches(ItemStack stack, String type) {
        if (stack == null || stack.isEmpty()) return false;
        return switch (type) {
            case "Шлем" -> isStandardHelmet(stack);
            case "Голова Джека" -> isJackHead(stack);
            case "Супермен" -> nameContains(stack, "superman", "супер", "сила супермена");
            case "Голова" -> stack.isOf(Items.PLAYER_HEAD);
            case "Сфера" -> stack.isOf(Items.PLAYER_HEAD) && !isJackHead(stack)
                    && !nameContains(stack, "superman", "супер", "сила супермена");
            default -> false;
        };
    }

    private static boolean isStandardHelmet(ItemStack stack) {
        return stack.isOf(Items.NETHERITE_HELMET) || stack.isOf(Items.DIAMOND_HELMET)
                || stack.isOf(Items.IRON_HELMET) || stack.isOf(Items.CHAINMAIL_HELMET)
                || stack.isOf(Items.GOLDEN_HELMET) || stack.isOf(Items.LEATHER_HELMET)
                || stack.isOf(Items.TURTLE_HELMET);
    }

    private static boolean isJackHead(ItemStack stack) {
        if (!stack.isOf(Items.PLAYER_HEAD) && !stack.isOf(Items.CARVED_PUMPKIN) && !stack.isOf(Items.JACK_O_LANTERN)) return false;
        return nameContains(stack, "jack", "джек", "голова джека");
    }

    private static boolean nameContains(ItemStack stack, String... needles) {
        String name = stack.getName().getString().toLowerCase(Locale.ROOT);
        for (String needle : needles) if (name.contains(needle)) return true;
        return false;
    }
}
