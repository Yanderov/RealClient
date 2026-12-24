package realclient.module.impl.player.autobp;

import net.minecraft.client.MinecraftClient;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.packet.c2s.play.UpdateSelectedSlotC2SPacket;
import net.minecraft.screen.slot.SlotActionType;

public class Bp0092 {

    public static void a() {
        if (MinecraftClient.getInstance().player != null && MinecraftClient.getInstance().player.networkHandler != null && MinecraftClient.getInstance().interactionManager != null) {
            int var0 = A(Items.COMPASS);
            if (var0 != -1) {
                MinecraftClient.getInstance().player.getInventory().setSelectedSlot(var0);
                MinecraftClient.getInstance().player.networkHandler.sendPacket(new UpdateSelectedSlotC2SPacket(var0));
            } else {
                int var1 = a(Items.COMPASS);
                if (var1 != -1) {
                    int var2 = MinecraftClient.getInstance().player.getInventory().getSelectedSlot();
                    MinecraftClient.getInstance()
                        .interactionManager
                        .clickSlot(MinecraftClient.getInstance().player.currentScreenHandler.syncId, var1, var2, SlotActionType.SWAP, MinecraftClient.getInstance().player);
                    MinecraftClient.getInstance().player.networkHandler.sendPacket(new UpdateSelectedSlotC2SPacket(var2));
                }
            }
        }
    }

    public static int a(Item item) {
        int var1 = -1;

        for (int var2 = 0; var2 < 36; var2++) {
            ItemStack var3 = MinecraftClient.getInstance().player.getInventory().getStack(var2);
            if (var3.getItem() == item) {
                var1 = var2;
                break;
            }
        }

        if (var1 < 9 && var1 != -1) {
            var1 += 36;
        }

        return var1;
    }

    public static int A(Item item) {
        for (int var1 = 0; var1 < 9; var1++) {
            if (MinecraftClient.getInstance().player.getInventory().getStack(var1).getItem() == item) {
                return var1;
            }
        }

        return -1;
    }

    public static int a(Item item, boolean bl) {
        if (MinecraftClient.getInstance().player == null) {
            return -1;
        }

        int var2 = bl ? 9 : Math.min(45, MinecraftClient.getInstance().player.getInventory().size());

        for (int var3 = 0; var3 < var2; var3++) {
            if (MinecraftClient.getInstance().player.getInventory().getStack(var3).getItem() == item) {
                return var3;
            }
        }

        return -1;
    }

}
