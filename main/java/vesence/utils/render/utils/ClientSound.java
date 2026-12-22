package vesence.utils.render.utils;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.Identifier;
import vesence.module.api.setting.impl.BooleanSetting;
import vesence.module.api.setting.impl.ModeSetting;
import vesence.module.api.setting.impl.SliderSetting;

/**
 * Client sound system ported from Celka (celestial): module enable/disable sounds and a
 * notification sound, each with its own on/off switch, pitch and volume, plus interface
 * presets. The only remaining generic UI sound is typing (all other interface triggers
 * resolve to silence, as before).
 */
@Environment(EnvType.CLIENT)
public final class ClientSound {
   private static final SoundEvent MODULE_ENABLE = SoundEvent.of(Identifier.of("vesence", "module.enable"));
   private static final SoundEvent MODULE_DISABLE = SoundEvent.of(Identifier.of("vesence", "module.disable"));
   private static final SoundEvent NOTIFICATION = SoundEvent.of(Identifier.of("vesence", "notification"));

   /** Set while a whole config/profile is switched, so hundreds of modules do not beep at once. */
   public static boolean suppressModuleToggle;

   private static final String PRESET_CELKA = "Celka";
   private static final String PRESET_MODULES_ONLY = "Только модули";
   private static final String PRESET_NOTIFICATIONS_ONLY = "Только уведомления";
   private static final String PRESET_OFF = "Тишина";

   public static final ModeSetting preset = new ModeSetting("Пресет звуков", PRESET_CELKA,
         PRESET_CELKA, PRESET_MODULES_ONLY, PRESET_NOTIFICATIONS_ONLY, PRESET_OFF);
   public static final BooleanSetting moduleEnableSound = new BooleanSetting("Звук включения модулей", true);
   public static final BooleanSetting moduleDisableSound = new BooleanSetting("Звук выключения модулей", true);
   public static final SliderSetting moduleSoundVolume = new SliderSetting("Громкость звука модулей", 1.0, 0.0, 1.0, 0.05);
   public static final SliderSetting moduleSoundPitch = new SliderSetting("Питч звука модулей", 1.0, 0.5, 2.0, 0.05);
   public static final BooleanSetting notificationSound = new BooleanSetting("Звук уведомлений", true);
   public static final SliderSetting notificationPitch = new SliderSetting("Питч звука уведомлений", 1.0, 0.1, 2.0, 0.1)
         .hidden(() -> !notificationSound.get());
   public static final SliderSetting notificationVolume = new SliderSetting("Громкость уведомлений", 1.0, 0.0, 1.0, 0.05)
         .hidden(() -> !notificationSound.get());

   private static String appliedPreset;
   private static boolean presetInitialized;

   private ClientSound() {
   }

   /**
    * Applies the picked preset only when the choice changes during the session.
    * The first call after startup just remembers the loaded preset: re-applying it
    * would overwrite the per-sound toggles restored from the config.
    */
   public static void tickPreset() {
      String current = preset.get();
      if (!presetInitialized) {
         presetInitialized = true;
         appliedPreset = current;
         return;
      }
      if (current.equals(appliedPreset)) return;
      appliedPreset = current;
      switch (current) {
         case PRESET_CELKA -> {
            moduleEnableSound.set(true);
            moduleDisableSound.set(true);
            notificationSound.set(true);
            moduleSoundVolume.setValue(1.0);
            moduleSoundPitch.setValue(1.0);
            notificationPitch.setValue(1.0);
            notificationVolume.setValue(1.0);
         }
         case PRESET_MODULES_ONLY -> {
            moduleEnableSound.set(true);
            moduleDisableSound.set(true);
            notificationSound.set(false);
         }
         case PRESET_NOTIFICATIONS_ONLY -> {
            moduleEnableSound.set(false);
            moduleDisableSound.set(false);
            notificationSound.set(true);
         }
         case PRESET_OFF -> {
            moduleEnableSound.set(false);
            moduleDisableSound.set(false);
            notificationSound.set(false);
         }
         default -> {
         }
      }
   }

   private static boolean soundModuleEnabled() {
      try {
         vesence.module.impl.misc.SettingSound module =
               vesence.Vesence.get.manager.get(vesence.module.impl.misc.SettingSound.class);
         return module != null && module.enable;
      } catch (Throwable ignored) {
         return true;
      }
   }

   private static void playUiEvent(SoundEvent event, float pitch, float volume) {
      try {
         MinecraftClient mc = MinecraftClient.getInstance();
         if (mc == null || mc.getSoundManager() == null) return;
         float safePitch = Math.max(0.1F, Math.min(2.0F, pitch));
         float safeVolume = Math.max(0.0F, Math.min(1.0F, volume));
         mc.execute(() -> {
            try {
               mc.getSoundManager().play(PositionedSoundInstance.ui(event, safePitch, safeVolume));
            } catch (Throwable ignored) {
            }
         });
      } catch (Throwable ignored) {
      }
   }

   /** Celka-style module toggle sound (module_enable / module_disable oggs). */
   public static void playModuleToggle(boolean enabled) {
      if (suppressModuleToggle) return;
      tickPreset();
      if (!soundModuleEnabled()) return;
      if (enabled && !moduleEnableSound.get()) return;
      if (!enabled && !moduleDisableSound.get()) return;
      playUiEvent(enabled ? MODULE_ENABLE : MODULE_DISABLE,
            moduleSoundPitch.get().floatValue(), moduleSoundVolume.get().floatValue());
   }

   /** Celka-style notification sound, played when a notification is shown. */
   public static void playNotification() {
      tickPreset();
      if (!soundModuleEnabled() || !notificationSound.get()) return;
      playUiEvent(NOTIFICATION, notificationPitch.get().floatValue(), notificationVolume.get().floatValue());
   }

   public static float getClientVolume() {
      return 1.0F;
   }

   public static float elementVolume(String trigger) {
      return 1.0F;
   }

   /** Only the typing sound survives of the generic interface triggers. */
   public static String resolveUiSound(String trigger) {
      return "typing".equals(trigger) ? "typing" : null;
   }
}
