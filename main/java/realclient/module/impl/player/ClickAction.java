package realclient.module.impl.player;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Items;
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
import realclient.utils.swap.NamedTaskScheduler;

/**
 * Quick actions by bind: add/remove the looked-at player from friends, and throw an
 * ender pearl (merged from the former ClickPearl module, Dimasik logic).
 *
 * <p>Pearl throwing is immediate and local: the previous slot is remembered, the pearl
 * slot is really selected (local + packet, not a silent packet only - with a silent
 * packet the client would "use" whatever the currently selected slot holds), the pearl
 * is thrown, and the previous slot is restored. Pearls from the main inventory are
 * SWAP-clicked into the next hotbar slot first and swapped back afterwards. No
 * movement-wait scheduling: the old legit scheduler deadlocked while WASD was held.
 */
@IModule(name = "ClickAction", description = "Действия по отдельным кнопкам", category = Category.PLAYER, bind = -1)
@Environment(EnvType.CLIENT)
public class ClickAction extends Module {
   private final BindSettings friendBind = new BindSettings("Кнопка друга", -1);
   private final BindSettings pearlBind = new BindSettings("Pearl key", -1);

   private boolean friendWasDown;
   private boolean pearlWasDown;
   private final NamedTaskScheduler scheduler = new NamedTaskScheduler();

   public ClickAction() {
      addSettings(new Setting[]{friendBind, pearlBind});
   }

   @Override
   public void onDisable() {
      friendWasDown = false;
      pearlWasDown = false;
      super.onDisable();
   }

   @EventInit
   public void onTick(ClientTickEvent event) {
      if (mc.player == null || mc.world == null || mc.interactionManager == null) return;
      boolean friendDown = mc.currentScreen == null && friendBind.isPressed();
      if (friendDown && !friendWasDown) onFriendPressed();
      friendWasDown = friendDown;

      boolean pearlDown = mc.currentScreen == null && pearlBind.isPressed();
      if (pearlDown && !pearlWasDown) throwPearl();
      pearlWasDown = pearlDown;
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
         int next = nextHotbarSlot(prevSlot);
         this.scheduler.queueTask(next, slot);
         InventoryActionUtil.selectSlot(next);
         mc.interactionManager.interactItem(mc.player, Hand.MAIN_HAND);
         if (next != prevSlot) {
            InventoryActionUtil.selectSlot(prevSlot);
         }
         this.scheduler.queueTask(next, slot);
      }
   }

   private int nextHotbarSlot(int selected) {
      return selected + 1 > 8 ? selected - 1 : selected + 1;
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
