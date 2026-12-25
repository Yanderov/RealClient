package realclient.module.impl.visuals;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.module.api.setting.impl.MultiBooleanSetting;

@IModule(
   name = "Removals",
   description = "Убирает различные элементы отрисовки",
   category = Category.VISUALS,
   bind = -1
)
@Environment(EnvType.CLIENT)
public class NoRender extends Module {

   public static final MultiBooleanSetting elements = new MultiBooleanSetting("Elements",
           new BooleanSetting("Fire Overlay", true),
           new BooleanSetting("Lava Overlay", false),
           new BooleanSetting("Water Overlay", false),
           new BooleanSetting("Block Overlay", false),
           new BooleanSetting("Portal Overlay", false),
           new BooleanSetting("Vignette", false),
           new BooleanSetting("Effect Icons", false),
           new BooleanSetting("Nausea", false),
           new BooleanSetting("Boss Bar", true),
           new BooleanSetting("Totem Animation", true),
           new BooleanSetting("Totem Particles", true),
           new BooleanSetting("Titles", true),
           new BooleanSetting("Scoreboard", true),
           new BooleanSetting("Camera Shake", true),
           new BooleanSetting("Bad Effects", true),
           new BooleanSetting("Enchantment Glint", false),
           new BooleanSetting("Wither Hearts", false),
           new BooleanSetting("Bad Hearts", false),
           new BooleanSetting("Rain", true),
           new BooleanSetting("Clouds", false),
           new BooleanSetting("Block Entities", false),
           new BooleanSetting("Shadows", false),
           new BooleanSetting("Particles", false),
           new BooleanSetting("Hit Particles", false),
           new BooleanSetting("Server Nametags", false),
           new BooleanSetting("Server Decorations", false)
   );

   public NoRender() {
      this.addSettings(elements);
   }

   public static boolean isElementActive(String element) {
      try {
         NoRender inst = realclient.RealClient.get.manager.get(NoRender.class);
         return inst != null && inst.enable && elements.get(element);
      } catch (Throwable ignored) {
         return false;
      }
   }

   public static boolean shouldHideBadEffectVisuals() {
      return isElementActive("Bad Effects");
   }
}
