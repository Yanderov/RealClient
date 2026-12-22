package vesence.module.impl.misc;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import vesence.module.api.Category;
import vesence.module.api.IModule;
import vesence.module.api.Module;
import vesence.module.api.setting.Setting;
import vesence.module.api.setting.impl.TitleSetting;
import vesence.utils.render.utils.ClientSound;

/**
 * Client sounds ported from Celka: module enable/disable sounds and the notification
 * sound (celestial:sounds/module/*, celestial:sounds/notifications/*), each behind its
 * own toggle with pitch/volume, plus interface presets. Typing clicks stay always-on.
 */
@IModule(
      name = "SettingSound",
      description = "Звуки клиента: модули, уведомления, пресеты (из Celka)",
      category = Category.MISC,
      bind = -1
)
@Environment(EnvType.CLIENT)
public final class SettingSound extends Module {
   private static final TitleSetting PRESET_TITLE = new TitleSetting("Пресет");
   private static final TitleSetting MODULES_TITLE = new TitleSetting("Модули");
   private static final TitleSetting NOTIFICATIONS_TITLE = new TitleSetting("Уведомления");

   public SettingSound() {
      this.defaultEnabled = true;
      this.addSettings(new Setting<?>[]{
            PRESET_TITLE, ClientSound.preset,
            MODULES_TITLE, ClientSound.moduleEnableSound, ClientSound.moduleDisableSound,
            ClientSound.moduleSoundVolume, ClientSound.moduleSoundPitch,
            NOTIFICATIONS_TITLE, ClientSound.notificationSound,
            ClientSound.notificationPitch, ClientSound.notificationVolume});
      ClientSound.tickPreset();
   }
}
