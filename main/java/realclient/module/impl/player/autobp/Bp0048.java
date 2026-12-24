package realclient.module.impl.player.autobp;

import net.minecraft.client.MinecraftClient;

import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.SlotActionType;

public class Bp0048 {
    public static int f_IKc2gWYkBt;
    public static int f_qwjrCFsQFn;
    public static int f_IcCJlNFZ0i;
    public static int f_S8YRTsxsmi;

    public static void a() {
    }

    public static boolean a(SlotActionType slotActionType, SlotActionType slotActionType2) {
        return slotActionType == slotActionType2 ? true : A(slotActionType) && A(slotActionType2);
    }

    public static boolean a(SlotActionType slotActionType) {
        return slotActionType == SlotActionType.QUICK_MOVE;
    }

    public static void a(int i, int j, SlotActionType slotActionType) {
        if (MinecraftClient.getInstance().interactionManager != null && MinecraftClient.getInstance().player != null) {
            a();
            MinecraftClient.getInstance().interactionManager.clickSlot(MinecraftClient.getInstance().player.playerScreenHandler.syncId, i, j, slotActionType, MinecraftClient.getInstance().player);
        }
    }

    public static void a(ScreenHandler screenHandler, int i) {
        if (screenHandler != null) {
            a();

            for (int var2 = 0; var2 < 36; var2++) {
                A(screenHandler, i, 1, SlotActionType.QUICK_MOVE);
            }
        }
    }

    public static boolean A(SlotActionType slotActionType) {
        return slotActionType == SlotActionType.PICKUP || slotActionType == SlotActionType.PICKUP_ALL;
    }

    public static void a(ScreenHandler screenHandler, int i, int j, SlotActionType slotActionType) {
        if (MinecraftClient.getInstance().interactionManager != null && screenHandler != null && MinecraftClient.getInstance().player != null) {
            a();
            A(screenHandler, i, j, slotActionType);
        }
    }

    public static void A(ScreenHandler screenHandler, int i, int j, SlotActionType slotActionType) {
        if (MinecraftClient.getInstance().interactionManager != null && screenHandler != null && MinecraftClient.getInstance().player != null) {
            MinecraftClient.getInstance().interactionManager.clickSlot(screenHandler.syncId, i, j, slotActionType, MinecraftClient.getInstance().player);
        }
    }

}
