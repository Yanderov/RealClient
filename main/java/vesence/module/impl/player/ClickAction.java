package vesence.module.impl.player;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import vesence.event.EventInit;
import vesence.event.lifecycle.ClientTickEvent;
import vesence.module.api.Category;
import vesence.module.api.IModule;
import vesence.module.api.Module;
import vesence.module.api.setting.Setting;
import vesence.module.api.setting.impl.BindSettings;
import vesence.utils.chat.ClientChat;
import vesence.utils.friends.FriendStorage;
import vesence.utils.swap.InventorySlotResult;
import vesence.utils.swap.InventoryUtils;

/**
 * Click actions on separate buttons. The pearl throw is Nursultan's ClickAction "throw-key": offhand pearl is
 * used as it is; a hotbar pearl is selected, thrown and the slot restored 3 ticks later; an inventory pearl is
 * swapped into the held slot, thrown and swapped back 4 ticks later.
 */
@IModule(name = "ClickAction", description = "Действия по отдельным кнопкам", category = Category.PLAYER, bind = -1)
@Environment(EnvType.CLIENT)
public class ClickAction extends Module {
   private final BindSettings pearlBind = new BindSettings("Кнопка пёрла", -1);
   private final BindSettings friendBind = new BindSettings("Кнопка друга", -1);

   private boolean pearlWasDown;
   private boolean friendWasDown;
   private int restoreTicks;
   private int restoreSlot = -1;
   private int swappedFrom = -1;

   public ClickAction() {
      addSettings(new Setting[]{pearlBind, friendBind});
   }

   @Override
   public void onDisable() {
      restore();
      pearlWasDown = false;
      friendWasDown = false;
      super.onDisable();
   }

   @EventInit
   public void onTick(ClientTickEvent event) {
      if (mc.player == null) return;
      if (restoreTicks > 0 && --restoreTicks == 0) restore();
      boolean screenOpen = mc.currentScreen != null;
      boolean pearlDown = !screenOpen && pearlBind.isPressed();
      boolean friendDown = !screenOpen && friendBind.isPressed();
      if (pearlDown && !pearlWasDown) throwPearl();
      if (friendDown && !friendWasDown) onFriendPressed();
      pearlWasDown = pearlDown;
      friendWasDown = friendDown;
   }

   private void throwPearl() {
      if (restoreTicks > 0 || mc.interactionManager == null || mc.getNetworkHandler() == null) return;
      if (mc.player.getItemCooldownManager().isCoolingDown(new ItemStack(Items.ENDER_PEARL))) return;
      if (mc.player.getOffHandStack().isOf(Items.ENDER_PEARL)) {
         useAtCamera(Hand.OFF_HAND);
         return;
      }
      int selected = mc.player.getInventory().getSelectedSlot();
      InventorySlotResult hotbar = findInHotbar(Items.ENDER_PEARL);
      if (hotbar.found()) {
         InventoryUtils.selectSlot(hotbar.slot());
         useAtCamera(Hand.MAIN_HAND);
         restoreSlot = selected;
         swappedFrom = -1;
         restoreTicks = 3;
         return;
      }
      InventorySlotResult inventory = findInInventory(Items.ENDER_PEARL);
      if (!inventory.found()) {
         ClientChat.info("ClickAction", "Ender pearl not found");
         return;
      }
      InventoryUtils.swapHotbar(inventory.slot(), selected);
      useAtCamera(Hand.MAIN_HAND);
      restoreSlot = selected;
      swappedFrom = inventory.slot();
      restoreTicks = 4;
   }

   private void restore() {
      restoreTicks = 0;
      if (mc.player == null || restoreSlot < 0) return;
      if (swappedFrom >= 0) {
         InventoryUtils.swapHotbar(swappedFrom, restoreSlot);
      } else {
         InventoryUtils.selectSlot(restoreSlot);
      }
      restoreSlot = -1;
      swappedFrom = -1;
   }

   private void onFriendPressed() {
      HitResult target = mc.crosshairTarget;
      if (target instanceof EntityHitResult hit && hit.getEntity() instanceof PlayerEntity player) {
         String name = player.getName().getString();
         if (FriendStorage.isFriend(name)) {
            FriendStorage.removeFriend(name);
         } else {
            FriendStorage.addFriend(name);
         }
      }
   }

   /**
    * The pearl flies where the camera looks. A silent aura / helper rotation used to overwrite the item
    * packet's angles, so the pearl went at the aura target instead; the guard keeps the camera angles.
    */
   private void useAtCamera(Hand hand) {
      boolean freeLook = vesence.utils.rotation.impl.FreeLookUtil.active;
      float yaw = mc.player.getYaw();
      float pitch = mc.player.getPitch();
      float camYaw = freeLook ? vesence.utils.rotation.impl.FreeLookUtil.freeYaw : yaw;
      float camPitch = freeLook ? vesence.utils.rotation.impl.FreeLookUtil.freePitch : pitch;
      mc.player.setYaw(camYaw);
      mc.player.setPitch(camPitch);
      try (var guard = vesence.utils.player.ServerAssistUseGuard.enter()) {
         mc.getNetworkHandler().sendPacket(new net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket.LookAndOnGround(
                 camYaw, camPitch, mc.player.isOnGround(), mc.player.horizontalCollision));
         InventoryUtils.use(hand);
      } finally {
         mc.player.setYaw(yaw);
         mc.player.setPitch(pitch);
      }
   }

   private InventorySlotResult findInHotbar(Item item) {
      for (int slot = 0; slot < 9; slot++) {
         ItemStack stack = mc.player.getInventory().getStack(slot);
         if (!stack.isEmpty() && stack.getItem() == item) return InventorySlotResult.of(slot, stack);
      }
      return InventorySlotResult.notFound();
   }

   private InventorySlotResult findInInventory(Item item) {
      for (int slot = 9; slot < 36; slot++) {
         ItemStack stack = mc.player.getInventory().getStack(slot);
         if (!stack.isEmpty() && stack.getItem() == item) return InventorySlotResult.of(slot, stack);
      }
      return InventorySlotResult.notFound();
   }
}
