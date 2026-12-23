package realclient.utils.render.utils;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

/**
 * All client interface sounds are removed: every trigger resolves to silence,
 * including typing, module toggles and notifications. The class keeps only the
 * small API surface existing callers use (SoundUtil, Module, BotManager, MenuPanel),
 * as silent no-ops.
 */
@Environment(EnvType.CLIENT)
public final class ClientSound {
   /** Kept for BotManager's profile-swap flag; there are no toggle sounds anymore. */
   public static boolean suppressModuleToggle;

   private ClientSound() {
   }

   /** No-op (sound presets were removed). */
   public static void tickPreset() {
   }

   /** Module toggle sounds live in the ClientSounds module (RealClient port, Type-3 default). */
   public static void playModuleToggle(boolean enabled) {
      if (suppressModuleToggle) return;
      realclient.module.impl.misc.ClientSounds.playToggle(enabled);
   }

   /** No-op: notification sounds are removed. */
   public static void playNotification() {
   }

   public static float getClientVolume() {
      realclient.module.impl.misc.ClientSounds module = realclient.module.impl.misc.ClientSounds.activeModule();
      return module != null ? module.volumeFraction() : 1.0F;
   }

   public static float elementVolume(String trigger) {
      return 1.0F;
   }

   /** Every interface trigger is silent now, typing included. */
   public static String resolveUiSound(String trigger) {
      return null;
   }
}
