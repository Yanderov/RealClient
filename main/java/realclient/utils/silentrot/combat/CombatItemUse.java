package realclient.utils.silentrot.combat;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.packet.c2s.play.PlayerInteractItemC2SPacket;
import net.minecraft.util.Hand;
import realclient.utils.inventory.ItemCooldownTracker;
import realclient.utils.swap.InventoryUtils;

/**
 * Использование предмета из оффхэнда / хотбара / инвентаря одним пакетом:
 * сначала левая рука, затем горячая панель (слот выбирается «тихо»), затем
 * предмет из инвентаря через обмен с выбранным слотом. Углы в пакете
 * использования можно задать явно (для бросков по взгляду / под ноги).
 */
public final class CombatItemUse {

    private CombatItemUse() {
    }

    private static void sendUse(MinecraftClient client, Hand hand, float yaw, float pitch) {
        ClientPlayerEntity player = client.player;
        if (player == null || client.world == null || client.getNetworkHandler() == null) {
            return;
        }
        try (net.minecraft.client.network.PendingUpdateManager pending = client.world.getPendingUpdateManager().incrementSequence()) {
            client.getNetworkHandler().sendPacket(new PlayerInteractItemC2SPacket(hand, pending.getSequence(), yaw, pitch));
        }
        player.swingHand(hand);
    }

    private static boolean usable(MinecraftClient client, ItemStack stack, Item item) {
        return stack != null && stack.isOf(item)
            && !client.player.getItemCooldownManager().isCoolingDown(stack)
            && !ItemCooldownTracker.isServerCooldownActive(stack);
    }

    /** Firework use in flight (original Silent behavior). */
    public static void use() {
        useItem(Items.FIREWORK_ROCKET);
    }

    public static void useItem(Item item) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null) return;
        useItem(item, client.player.getYaw(), client.player.getPitch());
    }

    public static void useItem(Item item, float yaw, float pitch) {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity player = client.player;
        if (item == null || player == null || client.world == null || client.interactionManager == null
            || player.currentScreenHandler != player.playerScreenHandler) {
            return;
        }
        if (usable(client, player.getOffHandStack(), item)) {
            sendUse(client, Hand.OFF_HAND, yaw, pitch);
            return;
        }
        int selected = player.getInventory().getSelectedSlot();
        int hotbar = InventoryUtils.findItemInHotbar(item);
        if (hotbar != -1 && usable(client, player.getInventory().getStack(hotbar), item)) {
            InventoryUtils.selectSlotSilent(hotbar);
            sendUse(client, Hand.MAIN_HAND, yaw, pitch);
            InventoryUtils.selectSlotSilent(selected);
            return;
        }
        int inventorySlot = InventoryUtils.findItemInInventory(item);
        if (inventorySlot == -1) {
            return;
        }
        InventoryUtils.swapHotbar(inventorySlot, selected);
        sendUse(client, Hand.MAIN_HAND, yaw, pitch);
        InventoryUtils.swapHotbar(inventorySlot, selected);
    }
}
