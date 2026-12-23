package realclient.utils.silentrot;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.screen.slot.SlotActionType;

/** Клики по слотам открытого контейнера для портированных модулей Silent. */
public final class InventoryClicks {
    private InventoryClicks() {
    }

    /** Shift-клик по слоту текущего открытого экранного обработчика. */
    public static void quickMoveSlot(int slot) {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity player = client.player;
        if (player != null && client.interactionManager != null) {
            client.interactionManager.clickSlot(player.currentScreenHandler.syncId, slot, 0, SlotActionType.QUICK_MOVE, player);
        }
    }

    /** Левый клик по слоту текущего обработчика, используемый для командного меню /ec. */
    public static void leftClickSlot(int slot) {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity player = client.player;
        if (player != null && client.interactionManager != null) {
            client.interactionManager.clickSlot(player.currentScreenHandler.syncId, slot, 0, SlotActionType.PICKUP, player);
        }
    }
}
