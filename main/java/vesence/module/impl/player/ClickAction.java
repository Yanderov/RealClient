package vesence.module.impl.player;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import vesence.event.EventInit;
import vesence.event.lifecycle.ClientTickEvent;
import vesence.module.api.Category;
import vesence.module.api.IModule;
import vesence.module.api.Module;
import vesence.module.api.setting.Setting;
import vesence.module.api.setting.impl.BindSettings;
import vesence.utils.friends.FriendStorage;

/** Adds/removes the looked-at player from friends by bind. (Pearl throwing lives in ClickPearl.) */
@IModule(name = "ClickAction", description = "Действия по отдельным кнопкам", category = Category.PLAYER, bind = -1)
@Environment(EnvType.CLIENT)
public class ClickAction extends Module {
   private final BindSettings friendBind = new BindSettings("Кнопка друга", -1);

   private boolean friendWasDown;

   public ClickAction() {
      addSettings(new Setting[]{friendBind});
   }

   @Override
   public void onDisable() {
      friendWasDown = false;
      super.onDisable();
   }

   @EventInit
   public void onTick(ClientTickEvent event) {
      if (mc.player == null) return;
      boolean friendDown = mc.currentScreen == null && friendBind.isPressed();
      if (friendDown && !friendWasDown) onFriendPressed();
      friendWasDown = friendDown;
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
}
