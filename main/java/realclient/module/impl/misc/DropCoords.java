package realclient.module.impl.misc;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.Setting;
import realclient.module.api.setting.impl.ModeSetting;
import realclient.module.api.setting.impl.StringSetting;

/**
 * One press = your coordinates go to the chosen chat: global ("!" prefix) or clan (/cc).
 * Put it on a bind; the module switches itself off right after sending.
 */
@IModule(name = "DropCoords", description = "Sends your coordinates to global or clan chat", category = Category.MISC, bind = -1)
@Environment(EnvType.CLIENT)
public class DropCoords extends Module {
   private final ModeSetting target = new ModeSetting("Where", "Clan", "Clan", "Global");
   private final StringSetting prefix = new StringSetting("Text", "My coordinates:");

   public DropCoords() {
      addSettings(new Setting[]{target, prefix});
   }

   @Override
   public void onEnable() {
      super.onEnable();
      if (mc.player != null && mc.getNetworkHandler() != null) {
         String coords = String.format("%s X: %d Y: %d Z: %d", prefix.get().trim(),
               mc.player.getBlockX(), mc.player.getBlockY(), mc.player.getBlockZ()).trim();
         if (target.is("Global")) {
            mc.getNetworkHandler().sendChatMessage("!" + coords);
         } else {
            mc.getNetworkHandler().sendChatCommand("cc " + coords);
         }
      }
      setState(false);
   }
}
