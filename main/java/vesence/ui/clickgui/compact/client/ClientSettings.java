package vesence.ui.clickgui.compact.client;

import java.util.ArrayList;
import java.util.List;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import vesence.module.api.setting.Setting;
import vesence.module.impl.misc.ClickGui;
import vesence.utils.render.utils.ClientSound;

@Environment(EnvType.CLIENT)
public final class ClientSettings {

   private static final List<Setting<?>> SETTINGS = new ArrayList<>();

   private ClientSettings() {
   }

   public static <T extends Setting<?>> T add(T setting) {
      SETTINGS.add(setting);
      return setting;
   }

   public static List<Setting<?>> getSettings() {
      ensureInit();
      return SETTINGS;
   }

   private static void ensureInit() {
      SETTINGS.clear();

      add(ClickGui.gui);
      add(ClickGui.guiAnimation);
      add(ClickGui.blurGui);
      add(ClickGui.blurStrength);
      add(ClickGui.guiStyle);
      add(ClickGui.motionBlurGui);
      add(ClickGui.motionBlurStrength);
      add(ClickGui.motionBlurTrail);
      add(ClickGui.motionBlurSoftness);
      add(ClickGui.waterRippleGui);
      add(ClickGui.shineGui);
      add(ClickGui.guiScale);
      add(ClickGui.guiAlpha);
      add(ClickGui.shadowGUI);
      add(ClickGui.shadowStrength);
      add(ClickGui.shadowAlpha);

      add(ClickGui.colorTitle);
      add(ClickGui.colorMode);
      add(ClickGui.customColor);

   }
}
