package realclient.utils.inventory;

import java.util.Locale;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.screen.GenericContainerScreenHandler;
import net.minecraft.screen.Generic3x3ContainerScreenHandler;
import net.minecraft.screen.HopperScreenHandler;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.ShulkerBoxScreenHandler;
import net.minecraft.screen.slot.SlotActionType;

@Environment(EnvType.CLIENT)
public final class ContainerTransfer {

    private static final MinecraftClient mc = MinecraftClient.getInstance();

    private ContainerTransfer() {
    }

    public static int containerSlotCount(ScreenHandler handler) {
        if (handler instanceof GenericContainerScreenHandler generic) {
            return generic.getRows() * 9;
        }
        if (handler instanceof ShulkerBoxScreenHandler) {
            return 27;
        }
        if (handler instanceof Generic3x3ContainerScreenHandler) {
            return 9;
        }
        if (handler instanceof HopperScreenHandler) {
            return 5;
        }
        return -1;
    }

    public static boolean isSupported(ScreenHandler handler) {
        return containerSlotCount(handler) > 0;
    }

    public static void storeAll() {
        ScreenHandler handler = handler();
        int count = containerSlotCount(handler);
        if (count < 0) {
            return;
        }
        for (int slot = count; slot < handler.slots.size(); slot++) {
            if (handler.getSlot(slot).hasStack()) {
                click(handler, slot, 0, SlotActionType.QUICK_MOVE);
            }
        }
    }

    public static void takeAll() {
        ScreenHandler handler = handler();
        int count = containerSlotCount(handler);
        if (count < 0) {
            return;
        }
        for (int slot = 0; slot < count && slot < handler.slots.size(); slot++) {
            if (handler.getSlot(slot).hasStack()) {
                click(handler, slot, 0, SlotActionType.QUICK_MOVE);
            }
        }
    }

    public static void dropAll() {
        ScreenHandler handler = handler();
        int count = containerSlotCount(handler);
        if (count < 0) {
            return;
        }
        for (int slot = 0; slot < count && slot < handler.slots.size(); slot++) {
            if (handler.getSlot(slot).hasStack()) {

                click(handler, slot, 1, SlotActionType.THROW);
            }
        }
    }

    public static void dropPlayerInventory() {
        ScreenHandler handler = handler();
        if (handler == null || mc.player == null || mc.interactionManager == null) {
            return;
        }

        for (var slot : handler.slots) {
            if (slot.inventory == mc.player.getInventory() && slot.hasStack()) {
                mc.interactionManager.clickSlot(
                        handler.syncId,
                        slot.id,
                        1,
                        SlotActionType.THROW,
                        mc.player
                );
            }
        }
    }

    public static boolean hasContainerItems() {
        ScreenHandler handler = handler();
        int count = containerSlotCount(handler);
        if (count < 0) {
            return false;
        }
        for (int slot = 0; slot < count && slot < handler.slots.size(); slot++) {
            if (handler.getSlot(slot).hasStack()) {
                return true;
            }
        }
        return false;
    }

    public static boolean hasPlayerItems() {
        ScreenHandler handler = handler();
        int count = containerSlotCount(handler);
        if (count < 0) {
            return false;
        }
        for (int slot = count; slot < handler.slots.size(); slot++) {
            if (handler.getSlot(slot).hasStack()) {
                return true;
            }
        }
        return false;
    }

    public static boolean hasPlayerInventoryItems() {
        ScreenHandler handler = handler();
        if (handler == null || mc.player == null) {
            return false;
        }

        for (var slot : handler.slots) {
            if (slot.inventory == mc.player.getInventory() && slot.hasStack()) {
                return true;
            }
        }
        return false;
    }

    public static boolean isBlockedContainer() {
        if (mc.currentScreen == null) {
            return false;
        }
        String title = mc.currentScreen.getTitle() != null ? mc.currentScreen.getTitle().getString() : "";
        if (isBlockedTitle(title)) {
            return true;
        }
        ScreenHandler handler = handler();
        if (handler instanceof GenericContainerScreenHandler generic
                && generic.getRows() >= 6
                && handler.slots.size() > 49) {
            ItemStack refresh = handler.getSlot(49).getStack();
            if (!refresh.isEmpty() && (refresh.isOf(Items.CLOCK) || refresh.isOf(Items.NETHER_STAR))) {
                return true;
            }
        }
        return false;
    }

    private static boolean isBlockedTitle(String rawTitle) {
        if (rawTitle == null) {
            return false;
        }
        String title = rawTitle.toLowerCase(Locale.ROOT).trim();
        return title.contains("\u0430\u0443\u043a\u0446\u0438\u043e\u043d")
                || title.contains("auction")
                || title.contains("\u043f\u043e\u0438\u0441\u043a")
                || title.contains("search")
                || title.contains("\u0445\u0440\u0430\u043d\u0438\u043b\u0438\u0449\u0435")
                || title.contains("\u043c\u0430\u0433\u0430\u0437\u0438\u043d")
                || title.contains("shop")
                || title.contains("market");
    }

    private static void click(ScreenHandler handler, int slot, int button, SlotActionType type) {
        if (mc.interactionManager == null || mc.player == null || handler == null) {
            return;
        }
        mc.interactionManager.clickSlot(handler.syncId, slot, button, type, mc.player);
    }

    private static ScreenHandler handler() {
        return mc.player == null ? null : mc.player.currentScreenHandler;
    }
}
