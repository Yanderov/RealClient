package vesence.module.impl.misc;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import vesence.module.api.Category;
import vesence.module.api.IModule;
import vesence.module.api.Module;
import vesence.module.api.setting.impl.SliderSetting;

import java.util.Set;

@IModule(
      name = "SettingSound",
      description = "Звуки клиента: пресеты, включение модулей, интерфейс и ванильные звуки",
      category = Category.MISC,
      bind = -1
)
@Environment(EnvType.CLIENT)
public final class SettingSound extends Module {
   private static final Set<String> QUIET_SOUND_IDS = Set.of(
         "entity.experience_bottle.throw",
         "entity.wither.spawn",
         "block.beacon.activate",
         "entity.splash_potion.throw",
         "entity.lingering_potion.throw",
         "item.mace.smash_air",
         "item.mace.smash_ground",
         "item.mace.smash_ground_heavy",
         "entity.player.attack.crit",
         "entity.player.attack.knockback",
         "entity.player.attack.nodamage",
         "entity.player.attack.strong",
         "entity.player.attack.sweep",
         "entity.player.attack.weak",
         "entity.generic.drink",
         "entity.generic.eat",
         "item.totem.use",
         "entity.ghast.shoot",
         "entity.generic.explode"
   );

   public static final SliderSetting vanillaVolume = new SliderSetting(
         "Громкость ванильных звуков",
         0.35,
         0.0,
         1.0,
         0.05,
         true
   );

   public SettingSound() {
      this.defaultEnabled = true;
      this.addSettings(
            vesence.utils.render.utils.ClientSound.preset,
            vesence.utils.render.utils.ClientSound.moduleSoundVolume,
            vesence.utils.render.utils.ClientSound.moduleSoundPitch,
            vanillaVolume);
      vesence.utils.render.utils.ClientSound.tickPreset();
   }

   /** Villagers, wandering traders and phantoms (the ones that appear after 5 sleepless nights). */
   private static boolean isQuietPrefix(String path) {
      return path.startsWith("entity.villager.")
            || path.startsWith("entity.wandering_trader.")
            || path.startsWith("entity.phantom.");
   }

   public static float adjustVolume(String namespace, String path, float volume) {
      if (!"minecraft".equals(namespace) || !(QUIET_SOUND_IDS.contains(path) || isQuietPrefix(path))) {
         return volume;
      }

      try {
         SettingSound module = vesence.Vesence.get.manager.get(SettingSound.class);
         if (module == null || !module.enable) {
            return volume;
         }
         return volume * vanillaVolume.get().floatValue();
      } catch (Throwable ignored) {
         return volume;
      }
   }
}
