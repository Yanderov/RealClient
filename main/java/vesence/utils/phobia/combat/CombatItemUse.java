package vesence.utils.phobia.combat;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.packet.c2s.play.PlayerInteractItemC2SPacket;
import net.minecraft.util.Hand;
import vesence.utils.inventory.ItemCooldownTracker;
import vesence.utils.swap.InventoryUtils;

/**
 * Использование фейерверка в полёте (Phobia CombatItemUse.use): сначала левая рука, затем горячая панель
 * (слот выбирается «тихо»), затем предмет из инвентаря через обмен с выбранным слотом.
 */
public final class CombatItemUse {

    private CombatItemUse() {
    }

    private static void sendUse(MinecraftClient client, Hand hand) {
        ClientPlayerEntity player = client.player;
        if (player == null || client.world == null || client.getNetworkHandler() == null) {
            return;
        }
        try (net.minecraft.client.network.PendingUpdateManager pending = client.world.getPendingUpdateManager().incrementSequence()) {
            client.getNetworkHandler().sendPacket(new PlayerInteractItemC2SPacket(hand, pending.getSequence(), player.getYaw(), player.getPitch()));
        }
        player.swingHand(hand);
    }

    private static boolean usable(MinecraftClient client, ItemStack stack) {
        return stack != null && stack.isOf(Items.FIREWORK_ROCKET)
            && !client.player.getItemCooldownManager().isCoolingDown(stack)
            && !ItemCooldownTracker.isServerCooldownActive(stack);
    }

    public static void use() {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity player = client.player;
        if (player == null || client.world == null || client.interactionManager == null
            || player.currentScreenHandler != player.playerScreenHandler) {
            return;
        }
        if (usable(client, player.getOffHandStack())) {
            sendUse(client, Hand.OFF_HAND);
            return;
        }
        int selected = player.getInventory().getSelectedSlot();
        int hotbar = InventoryUtils.findItemInHotbar(Items.FIREWORK_ROCKET);
        if (hotbar != -1 && usable(client, player.getInventory().getStack(hotbar))) {
            InventoryUtils.selectSlotSilent(hotbar);
            sendUse(client, Hand.MAIN_HAND);
            InventoryUtils.selectSlotSilent(selected);
            return;
        }
        int inventorySlot = InventoryUtils.findItemInInventory(Items.FIREWORK_ROCKET);
        if (inventorySlot == -1) {
            return;
        }
        InventoryUtils.swapHotbar(inventorySlot, selected);
        sendUse(client, Hand.MAIN_HAND);
        InventoryUtils.swapHotbar(inventorySlot, selected);
    }
}
