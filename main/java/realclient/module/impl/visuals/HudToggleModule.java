package realclient.module.impl.visuals;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import realclient.RealClient;
import realclient.module.api.Category;
import realclient.module.api.Module;

@Environment(EnvType.CLIENT)
public class HudToggleModule extends Module {

   private final String elementName;
   private boolean settingsAttached = false;

   /** Elements shown out of the box, so a fresh install is not an empty screen. */
   private static final java.util.Set<String> DEFAULT_ON = java.util.Set.of(
         "Watermark", "Keybinds", "Target Hud", "Potions List", "Notifications");

   public HudToggleModule(String displayName, String elementName) {
      super(displayName, Category.DISPLAY);
      this.elementName = elementName;
      this.defaultEnabled = DEFAULT_ON.contains(elementName);

      attachElementSettings();
   }

   private Hud hud() {
      if (RealClient.get == null || RealClient.get.manager == null) {
         return null;
      }
      return RealClient.get.manager.get(Hud.class);
   }

   private HudElement element() {
      Hud hud = hud();
      if (hud == null) {
         return null;
      }
      for (HudElement element : hud.getHudElements()) {
         if (element.name.equals(elementName)) {
            return element;
         }
      }
      return null;
   }

   public void attachElementSettings() {
      if (settingsAttached) {
         return;
      }
      HudElement element = element();
      if (element == null) {
         return;
      }

      addSetting(element.scaleSetting);

      for (var s : element.settings) {
         addSetting(s);
      }
      for (var s : element.modeSettings) {
         addSetting(s);
      }
      for (var s : element.multiBooleanSettings) {
         addSetting(s);
      }
      for (var s : element.sliderSettings) {
         addSetting(s);
      }
      for (var s : element.bottomSettings) {
         addSetting(s);
      }
      for (var s : element.bottomModeSettings) {
         addSetting(s);
      }
      for (var s : element.bottomMultiBooleanSettings) {
         addSetting(s);
      }
      for (var s : element.bottomSliderSettings) {
         addSetting(s);
      }

      settingsAttached = true;
   }

   public void syncFromHud() {
      Hud hud = hud();
      if (hud != null) {
         this.enable = hud.isElementEnabled(elementName);
      }
   }

   public String elementName() {
      return elementName;
   }

   /** The saved on/off state follows what the HUD really shows. */
   @Override
   public com.google.gson.JsonObject save() {
      syncFromHud();
      return super.save();
   }

   public void syncToHud() {
      Hud hud = hud();
      if (hud != null) {
         hud.setElementEnabled(elementName, this.enable);
      }
   }

   @Override
   public void onEnable() {
      super.onEnable();
      Hud hud = hud();
      if (hud != null) {
         hud.setElementEnabled(elementName, true);

         if (!hud.enable) {
            hud.setState(true);
         }
      }
   }

   @Override
   public void onDisable() {
      super.onDisable();
      Hud hud = hud();
      if (hud != null) {
         hud.setElementEnabled(elementName, false);
      }
   }
}
