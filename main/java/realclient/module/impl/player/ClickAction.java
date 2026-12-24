package realclient.module.impl.player;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Items;
import net.minecraft.network.packet.c2s.play.CloseHandledScreenC2SPacket;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import realclient.event.EventInit;
import realclient.event.lifecycle.ClientTickEvent;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.Setting;
import realclient.module.api.setting.impl.BindSettings;
import realclient.utils.friends.FriendStorage;
import realclient.utils.player.InventoryActionUtil;

/**
 * Quick actions by bind: add/remove the looked-at player from friends, and throw an
 * ender pearl (merged from the former ClickPearl module, Dimasik logic).
 *
 * <p>Pearl throwing is immediate and local: the previous slot is remembered, the pearl
 * slot is really selected (local + packet, not a silent packet only - with a silent
 * packet the client would "use" whatever the currently selected slot holds), the pearl
 * is thrown, and the previous slot is restored. Pearls from the main inventory follow
 * the ClickPearl step sequence: SWAP into the selected hotbar slot now, throw two
 * ticks later, SWAP back two ticks after that (+ container close sync). Doing
 * swap+throw+swapback in a single tick gets the throw rejected by the server.
 */
@IModule(name = "ClickAction", description = "Действия по отдельным кнопкам", category = Category.PLAYER, bind = -1)
@Environment(EnvType.CLIENT)
public class ClickAction extends Module {
   private final BindSettings friendBind = new BindSettings("Кнопка друга", -1);
   private final BindSettings pearlBind = new BindSettings("Pearl key", -1);

   private boolean friendWasDown;
   private boolean pearlWasDown;

   // Inventory-pearl sequence state (stage 1 = waiting to throw, 2 = waiting to swap back).
   private int pendingStage;
   private int pendingInvSlot = -1;
   private int pendingHotbarSlot = -1;
   private int pendingAtTick;

   public ClickAction() {
      addSettings(new Setting[]{friendBind, pearlBind});
   }

   @Override
   public void onDisable() {
      friendWasDown = false;
      pearlWasDown = false;
      clearPending();
      super.onDisable();
   }

   @EventInit
   public void onTick(ClientTickEvent event) {
      if (mc.player == null || mc.world == null || mc.interactionManager == null) {
         clearPending();
         return;
      }
      tickPendingPearl();
      boolean friendDown = mc.currentScreen == null && friendBind.isPressed();
      if (friendDown && !friendWasDown) onFriendPressed();
      friendWasDown = friendDown;

      boolean pearlDown = mc.currentScreen == null && pearlBind.isPressed();
      if (pearlDown && !pearlWasDown) throwPearl();
      pearlWasDown = pearlDown;
   }

   private void clearPending() {
      this.pendingStage = 0;
      this.pendingInvSlot = -1;
      this.pendingHotbarSlot = -1;
   }

   private void tickPendingPearl() {
      if (this.pendingStage == 0) return;
      if (mc.currentScreen != null) {
         clearPending();
         return;
      }
      if (mc.player.age < this.pendingAtTick) return;
      if (this.pendingStage == 1) {
         boolean heldPearl = mc.player.getMainHandStack().isOf(Items.ENDER_PEARL);
         boolean cooling = mc.player.getItemCooldownManager()
                 .isCoolingDown(Items.ENDER_PEARL.getDefaultStack());
         if (heldPearl && !cooling) {
            mc.interactionManager.interactItem(mc.player, Hand.MAIN_HAND);
         }
         this.pendingStage = 2;
         this.pendingAtTick = mc.player.age + 1;
      } else {
         int syncId = mc.player.playerScreenHandler.syncId;
         realclient.utils.swap.InventoryUtils.swapHotbar(this.pendingInvSlot, this.pendingHotbarSlot);
         if (mc.player.networkHandler != null) {
            mc.player.networkHandler.sendPacket(new CloseHandledScreenC2SPacket(syncId));
         }
         clearPending();
      }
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

   private void throwPearl() {
      if (this.pendingStage != 0) return;
      int slot = findPearlSlot();
      if (slot < 0) return;
      int prevSlot = mc.player.getInventory().getSelectedSlot();
      if (slot < 9) {
         InventoryActionUtil.selectSlot(slot);
         mc.interactionManager.interactItem(mc.player, Hand.MAIN_HAND);
         if (slot != prevSlot) {
            InventoryActionUtil.selectSlot(prevSlot);
         }
      } else {
         // ElytraSwap-style swap: InventoryUtils.swapHotbar stands still first
         // (zero input + stop sprint), without which ReallyWorld anti-cheat
         // cancels the click while moving and the pearl never reaches the hand.
         // Throw 1 tick later, swap back 1 tick after that (ElytraSwap phases).
         realclient.utils.swap.InventoryUtils.swapHotbar(slot, prevSlot);
         this.pendingInvSlot = slot;
         this.pendingHotbarSlot = prevSlot;
         this.pendingStage = 1;
         this.pendingAtTick = mc.player.age + 1;
      }
   }

   /** @return inventory index 0-35 of the first ender pearl stack, or -1. */
   private int findPearlSlot() {
      for (int i = 0; i < 36; i++) {
         if (mc.player.getInventory().getStack(i).isOf(Items.ENDER_PEARL)) {
            return i;
         }
      }
      return -1;
   }
}
