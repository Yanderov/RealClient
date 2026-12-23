package realclient.utils.swap;

import net.minecraft.client.MinecraftClient;
import net.minecraft.network.packet.c2s.play.CloseHandledScreenC2SPacket;
import net.minecraft.screen.slot.SlotActionType;

/** Minimal inventory helpers needed by the swap scheduler (ported from Silent's InventoryUtils). */
public final class InventoryUtils {
   private static final MinecraftClient minecraftClient = MinecraftClient.getInstance();

   private InventoryUtils() {
   }

   public static boolean hasCursorStack() {
      return minecraftClient.player != null && !minecraftClient.player.currentScreenHandler.getCursorStack().isEmpty();
   }

   public static int findEmptySlot() {
      if (minecraftClient.player == null) return -1;
      for (int slot = 9; slot < 36; slot++) {
         if (minecraftClient.player.getInventory().getStack(slot).isEmpty()) return slot;
      }
      for (int slot = 0; slot < 9; slot++) {
         if (minecraftClient.player.getInventory().getStack(slot).isEmpty()) return slot + 36;
      }
      return -1;
   }

   /**
    * Антикиты (ReallyWorld и др.) отменяют клики по инвентарю, пока игрок двигается или бежит. Перед кликом сообщаем серверу
    * нулевой ввод (WASD/прыжок/спринт сняты) и запоминаем его как последний — на следующем тике клиент сам отправит реальный ввод.
    */
   public static void standStill() {
      net.minecraft.client.network.ClientPlayerEntity player = minecraftClient.player;
      if (player == null || player.networkHandler == null) return;
      net.minecraft.util.PlayerInput last = player.lastPlayerInput;
      if (last.forward() || last.backward() || last.left() || last.right() || last.jump() || last.sprint()) {
         net.minecraft.util.PlayerInput zero = new net.minecraft.util.PlayerInput(false, false, false, false, false, last.sneak(), false);
         player.networkHandler.sendPacket(new net.minecraft.network.packet.c2s.play.PlayerInputC2SPacket(zero));
         player.lastPlayerInput = zero;
      }
      if (player.lastSprinting) {
         player.networkHandler.sendPacket(new net.minecraft.network.packet.c2s.play.ClientCommandC2SPacket(
                 player, net.minecraft.network.packet.c2s.play.ClientCommandC2SPacket.Mode.STOP_SPRINTING));
         player.lastSprinting = false;
      }
   }

   public static void click(int slot, int button, SlotActionType type) {
      if (minecraftClient.player != null && minecraftClient.interactionManager != null && slot != -1) {
         standStill();
         minecraftClient.interactionManager.clickSlot(
                 minecraftClient.player.currentScreenHandler.syncId, slot, button, type, minecraftClient.player);
      }
   }

   public static boolean dropCursorStack() {
      if (!hasCursorStack()) return true;
      int empty = findEmptySlot();
      click(empty != -1 ? empty : 36, 0, SlotActionType.PICKUP);
      return true;
   }

   public static void closeScreen() {
      if (minecraftClient.player != null && minecraftClient.getNetworkHandler() != null) {
         minecraftClient.getNetworkHandler().sendPacket(
                 new CloseHandledScreenC2SPacket(minecraftClient.player.currentScreenHandler.syncId));
      }
   }

   public static int currentSlot() {
      return minecraftClient.player != null ? minecraftClient.player.getInventory().getSelectedSlot() : 0;
   }

   public static void selectSlot(int slot) {
      if (minecraftClient.player == null || slot < 0 || slot > 8) return;
      minecraftClient.player.getInventory().setSelectedSlot(slot);
      selectSlotSilent(slot);
   }

   public static void selectSlotSilent(int slot) {
      if (minecraftClient.player != null && minecraftClient.getNetworkHandler() != null && slot >= 0 && slot <= 8) {
         minecraftClient.getNetworkHandler().sendPacket(new net.minecraft.network.packet.c2s.play.UpdateSelectedSlotC2SPacket(slot));
      }
   }

   public static void use(net.minecraft.util.Hand hand) {
      if (minecraftClient.player != null && minecraftClient.interactionManager != null) {
         minecraftClient.interactionManager.interactItem(minecraftClient.player, hand);
      }
   }

   /** Swaps an inventory screen slot with a hotbar slot (number key swap). */
   public static void swapHotbar(int screenSlot, int hotbarSlot) {
      click(screenSlot, hotbarSlot, SlotActionType.SWAP);
   }

   public static int findItemInHotbar(net.minecraft.item.Item item) {
      if (minecraftClient.player == null) return -1;
      for (int slot = 0; slot < 9; slot++) {
         var stack = minecraftClient.player.getInventory().getStack(slot);
         if (!stack.isEmpty() && stack.getItem() == item) return slot;
      }
      return -1;
   }

   public static int findItemInInventory(net.minecraft.item.Item item) {
      if (minecraftClient.player == null) return -1;
      for (int slot = 9; slot < 36; slot++) {
         var stack = minecraftClient.player.getInventory().getStack(slot);
         if (!stack.isEmpty() && stack.getItem() == item) return slot;
      }
      return -1;
   }

   public static int findItemAnywhere(net.minecraft.item.Item item) {
      int hotbar = findItemInHotbar(item);
      return hotbar != -1 ? hotbar : findItemInInventory(item);
   }

   public static void sendUsePacket(net.minecraft.util.Hand hand) {
      use(hand);
   }
}