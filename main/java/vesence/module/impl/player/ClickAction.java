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
import vesence.utils.combat.ServerActionCoordinator;
import vesence.utils.friends.FriendStorage;
import vesence.utils.player.InventoryActionUtil;
import vesence.utils.rotation.impl.MoveComponent;
import vesence.utils.swap.InventorySlotResult;
import vesence.utils.swap.InventoryUtils;

/**
 * Click actions on separate buttons. The pearl throw: an offhand pearl is used as-is; a
 * hotbar/inventory pearl is swapped in under the AutoSwap legit flow (server lock +
 * movement stop), thrown, and restored the same way — plain select+use in one tick flagged.
 */
@IModule(name = "ClickAction", description = "Действия по отдельным кнопкам", category = Category.PLAYER, bind = -1)
@Environment(EnvType.CLIENT)
public class ClickAction extends Module {
   private enum Phase { IDLE, EQUIP_LOCKED, THROW, RESTORE_LOCKED }

   private static final String LOCK_OWNER = "ClickPearl";
   private static final long LOCK_TIMEOUT_MS = 300L;

   private final BindSettings pearlBind = new BindSettings("Кнопка пёрла", -1);
   private final BindSettings friendBind = new BindSettings("Кнопка друга", -1);

   private boolean pearlWasDown;
   private boolean friendWasDown;
   private Phase phase = Phase.IDLE;
   private int pearlSlot = -1;
   private int prevSelected = -1;
   private boolean wasHotbarPearl;
   private boolean lockHeld;
   private boolean lockApplied;
   private long lockStartTime;

   public ClickAction() {
      addSettings(new Setting[]{pearlBind, friendBind});
   }

   @Override
   public void onDisable() {
      clearLock();
      // Best effort restore if we are mid-throw.
      if (this.phase == Phase.RESTORE_LOCKED || this.phase == Phase.THROW) {
         restoreSelection();
      }
      this.phase = Phase.IDLE;
      this.pearlSlot = -1;
      pearlWasDown = false;
      friendWasDown = false;
      super.onDisable();
   }

   @EventInit
   public void onTick(ClientTickEvent event) {
      if (mc.player == null) {
         clearLock();
         this.phase = Phase.IDLE;
         return;
      }
      boolean screenOpen = mc.currentScreen != null;
      boolean pearlDown = !screenOpen && pearlBind.isPressed();
      boolean friendDown = !screenOpen && friendBind.isPressed();

      switch (this.phase) {
         case IDLE -> {
            if (pearlDown && !pearlWasDown) startPearl();
         }
         case EQUIP_LOCKED -> {
            if (tickLockedSwap(this::equipPearl)) {
               this.phase = Phase.THROW;
            }
         }
         case THROW -> {
            useAtCamera(Hand.MAIN_HAND);
            this.phase = Phase.RESTORE_LOCKED;
         }
         case RESTORE_LOCKED -> {
            if (tickLockedSwap(this::restoreSelection)) {
               this.phase = Phase.IDLE;
               this.pearlSlot = -1;
            }
         }
      }

      if (friendDown && !friendWasDown) onFriendPressed();
      pearlWasDown = pearlDown;
      friendWasDown = friendDown;
   }

   private void startPearl() {
      if (mc.interactionManager == null || mc.getNetworkHandler() == null) return;
      if (mc.player.getItemCooldownManager().isCoolingDown(new ItemStack(Items.ENDER_PEARL))) return;
      if (mc.player.getOffHandStack().isOf(Items.ENDER_PEARL)) {
         useAtCamera(Hand.OFF_HAND);
         return;
      }
      int selected = mc.player.getInventory().getSelectedSlot();
      InventorySlotResult hotbar = findInHotbar(Items.ENDER_PEARL);
      if (hotbar.found()) {
         this.pearlSlot = hotbar.slot();
         this.wasHotbarPearl = true;
         this.prevSelected = selected;
         this.phase = Phase.EQUIP_LOCKED;
         return;
      }
      InventorySlotResult inventory = findInInventory(Items.ENDER_PEARL);
      if (!inventory.found()) {
         ClientChat.info("ClickAction", "Ender pearl not found");
         return;
      }
      this.pearlSlot = inventory.slot();
      this.wasHotbarPearl = false;
      this.prevSelected = selected;
      this.phase = Phase.EQUIP_LOCKED;
   }

   private void equipPearl() {
      if (this.wasHotbarPearl) {
         InventoryActionUtil.selectSlot(this.pearlSlot);
      } else {
         InventoryActionUtil.swapWithHotbar(this.pearlSlot, this.prevSelected);
      }
   }

   private void restoreSelection() {
      if (this.pearlSlot < 0) return;
      if (this.wasHotbarPearl) {
         InventoryActionUtil.selectSlot(this.prevSelected);
      } else {
         InventoryActionUtil.swapWithHotbar(this.pearlSlot, this.prevSelected);
         InventoryActionUtil.selectSlot(this.prevSelected);
      }
   }

   /** One tick of the AutoSwap legit flow; true on the tick the swap action ran. */
   private boolean tickLockedSwap(Runnable action) {
      long now = System.currentTimeMillis();
      if (this.lockHeld && !ServerActionCoordinator.isOwnedBy(LOCK_OWNER)) {
         clearLock();
         return false;
      }
      if (ServerActionCoordinator.isCombatBlocked() && !ServerActionCoordinator.isOwnedBy(LOCK_OWNER)) {
         return false;
      }
      if (!this.lockHeld) {
         if (!acquireOrRefreshAction(5)) return false;
         MoveComponent.acquireStop(LOCK_OWNER);
         this.lockHeld = true;
         this.lockApplied = false;
         this.lockStartTime = now;
         return false;
      }
      if (!acquireOrRefreshAction(5)) {
         clearLock();
         return false;
      }
      if (!this.lockApplied) {
         this.lockApplied = true;
         return false;
      }
      if (mc.currentScreen != null) {
         if (now - this.lockStartTime > LOCK_TIMEOUT_MS) clearLock();
         return false;
      }
      action.run();
      clearLock();
      return true;
   }

   private void clearLock() {
      if (this.lockHeld) {
         MoveComponent.releaseStop(LOCK_OWNER);
         this.lockHeld = false;
         this.lockApplied = false;
      }
      if (ServerActionCoordinator.isOwnedBy(LOCK_OWNER)) {
         ServerActionCoordinator.release(LOCK_OWNER, 2);
      }
   }

   private boolean acquireOrRefreshAction(int leaseTicks) {
      if (ServerActionCoordinator.isOwnedBy(LOCK_OWNER)) {
         return ServerActionCoordinator.refresh(LOCK_OWNER, leaseTicks);
      }
      return ServerActionCoordinator.tryAcquire(LOCK_OWNER, leaseTicks);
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
