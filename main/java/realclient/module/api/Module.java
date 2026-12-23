package realclient.module.api;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import realclient.RealClient;
import realclient.event.EventManager;
import realclient.module.api.setting.Config;
import realclient.module.api.setting.Setting;
import realclient.module.api.setting.impl.BindSettings;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.module.api.setting.impl.HueSetting;
import realclient.module.api.setting.impl.ListSetting;
import realclient.module.api.setting.impl.ModeSetting;
import realclient.module.api.setting.impl.MultiBooleanSetting;
import realclient.module.api.setting.impl.RangeSliderSetting;
import realclient.module.api.setting.impl.SliderSetting;
import realclient.module.api.setting.impl.StringSetting;
import realclient.module.api.setting.impl.ThemeSetting;
import realclient.module.Theme;

import realclient.renderengine.render.Renderer2D;
import realclient.utils.render.ColorUtil;
import realclient.utils.render.math.animation.Translate;
import realclient.utils.render.math.animation.anim.util.Animation2;
import realclient.utils.render.math.animation.anim.util.Easings;
import realclient.utils.render.math.animation.impl.EaseInOutQuad;
import realclient.utils.notifications.Notifications;
import realclient.utils.render.text.ColorFormat;
import realclient.utils.render.text.FontRegistry;
import realclient.utils.render.utils.ClientSound;

@Environment(EnvType.CLIENT)
public class Module extends Config {
   public IModule module = this.getClass().getAnnotation(IModule.class);
   public static MinecraftClient mc = MinecraftClient.getInstance();
   public String name;
   public int bind;
   public boolean enable;
   public boolean defaultEnabled = false;
   public boolean open = false;
   public Category category;
   public String displayName;
   public String description;
   public boolean binding;
   public boolean isRender = true;

   public boolean hiddenFromGui = false;
   public boolean hiddenFromBinds = false;
   public Translate a = new Translate(0.0F, 0.0F);
   public Animation2 animation = new Animation2();
   public realclient.utils.render.math.animation.Animation animation1 = new EaseInOutQuad(300, 1.0);
   public realclient.utils.render.math.animation.Animation animation2 = new EaseInOutQuad(300, 1.0);
   public final Animation2 mAnim = new Animation2();
   public realclient.utils.render.math.animation.Animation animation3 = new EaseInOutQuad(300, 1.0);
   public realclient.utils.render.math.animation.Animation animation4 = new EaseInOutQuad(300, 1.0);
   public final Animation2 textScaleAnim = new Animation2();
   public final Animation2 settingsIconHoverAnim = new Animation2();

   public Module() {
      this.name = this.module.name();
      this.category = this.module.category();
      if (this.module.bind() == 0) {
         this.bind = -1;
      } else {
         this.bind = this.module.bind();
      }

      this.enable = false;
      this.description = this.module.description();
      this.displayName = this.name;
   }

   public Module(String name, Category category) {
      this.name = name;
      this.category = category;
      this.enable = false;
      this.displayName = name;
      this.description = "";
      this.bind = -1;
   }

   public void onEnable() {
      try {
         EventManager.register(this);
      } catch (Exception var2) {
         var2.printStackTrace();
         this.enable = false;
         return;
      }

      ClientSound.playModuleToggle(true);

      this.mAnim.run(1.0, 0.24F, Easings.QUART_OUT);
   }

   public void onDisable() {
      EventManager.unregister(this);
      ClientSound.playModuleToggle(false);

      this.mAnim.run(0.0, 0.24F, Easings.QUART_OUT);
   }

   public String getDisplayName() {
      return this.displayName;
   }

   public boolean supportsBinds() {
      return true;
   }

   public void toggle() {
      boolean target = !this.enable;
      this.setState(target);

      if (this.enable == target) {
         if (target) {
            Notifications.add(realclient.utils.lang.Lang.tr(this.name) + realclient.utils.lang.Lang.t(" активирован", " enabled"),
                    "i", FontRegistry.MON, FontRegistry.SF_MEDIUM);
         } else {
            Notifications.add(realclient.utils.lang.Lang.tr(this.name) + realclient.utils.lang.Lang.t(" деактивирован", " disabled"),
                    "s", FontRegistry.MON, FontRegistry.SF_MEDIUM);
         }
      }

        if (RealClient.get != null && RealClient.get.configManager != null) {
           RealClient.get.configManager.autoSave();
        }
   }

   public String bindLabel() {
      return realclient.utils.render.utils.KeyUtil.getKey(this.bind);
   }

   public JsonObject save() {
      JsonObject object = new JsonObject();
      if (this.enable) {
         object.addProperty("enable", this.enable);
      }

      if (this.supportsBinds() && this.bind != 0) {
         object.addProperty("keyIndex", this.bind);
      }

      JsonObject propertiesObject = new JsonObject();

      java.util.Map<String, Integer> nameCounts = new java.util.HashMap<>();

      for (Setting set : this.getSettings()) {
         String key = uniqueKey(nameCounts, set.name);
         if (set instanceof BooleanSetting) {
            propertiesObject.addProperty(key, ((BooleanSetting)set).get());
         } else if (set instanceof ModeSetting modeSetting) {

            propertiesObject.addProperty(key, modeSetting.currentMode);
            if (!modeSetting.getFavoriteModes().isEmpty()) {
               JsonArray favorites = new JsonArray();
               for (String favorite : modeSetting.getFavoriteModes()) favorites.add(favorite);
               propertiesObject.add(key + "$favorites", favorites);
            }
         } else if (set instanceof SliderSetting) {
            propertiesObject.addProperty(key, ((SliderSetting)set).current);
         } else if (set instanceof RangeSliderSetting) {
            JsonObject rangeObject = new JsonObject();
            rangeObject.addProperty("from", ((RangeSliderSetting)set).valueFrom);
            rangeObject.addProperty("to", ((RangeSliderSetting)set).valueTo);
            propertiesObject.add(key, rangeObject);
          } else if (set instanceof BindSettings) {
             BindSettings bs = (BindSettings) set;
             propertiesObject.addProperty(key, bs.key);

         } else if (set instanceof StringSetting) {
            propertiesObject.addProperty(key, ((StringSetting)set).input);
         } else if (set instanceof HueSetting) {

            HueSetting hue = (HueSetting) set;
            JsonObject hueObject = new JsonObject();
            hueObject.addProperty("h", hue.current);
            hueObject.addProperty("s", hue.saturation);
            hueObject.addProperty("b", hue.brightness);
            hueObject.addProperty("a", hue.alpha);
            propertiesObject.add(key, hueObject);
         } else if (set instanceof MultiBooleanSetting) {
            JsonObject multiBoolObject = new JsonObject();

            for (BooleanSetting boolSetting : ((MultiBooleanSetting)set).settings) {
               multiBoolObject.addProperty(boolSetting.name, boolSetting.get());
            }

            propertiesObject.add(key, multiBoolObject);
         } else if (set instanceof ListSetting) {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < ((ListSetting)set).selected.size(); i++) {
               sb.append(((ListSetting)set).selected.get(i));
               if (i < ((ListSetting)set).selected.size() - 1) {
                  sb.append(",");
               }
            }
            propertiesObject.addProperty(key, sb.toString());
         } else if (set instanceof ThemeSetting) {
            propertiesObject.addProperty(key, ((ThemeSetting)set).get().name());
         }
      }

      object.add("Settings", propertiesObject);
      return object;
   }

   private static String uniqueKey(java.util.Map<String, Integer> counts, String name) {
      int count = counts.getOrDefault(name, 0) + 1;
      counts.put(name, count);
      return count == 1 ? name : name + "#" + count;
   }

   public void load(JsonObject object) {
      if (object != null) {
         if (this.supportsBinds() && object.has("keyIndex")) {
            this.bind = object.get("keyIndex").getAsInt();
         } else if (!this.supportsBinds()) {
            this.bind = -1;
            this.binding = false;
         }

         java.util.Map<String, Integer> loadNameCounts = new java.util.HashMap<>();

         for (Setting set : this.getSettings()) {
            JsonObject propertiesObject = object.getAsJsonObject("Settings");
            if (set == null || propertiesObject == null) continue;

            String key = uniqueKey(loadNameCounts, set.name);

            if (!propertiesObject.has(key)) continue;
            try {
               if (set instanceof BooleanSetting) {
                  ((BooleanSetting)set).set(propertiesObject.get(key).getAsBoolean());
               } else if (set instanceof ModeSetting modeSetting) {
                  JsonElement modeElement = propertiesObject.get(key);
                  modeSetting.setFavoriteModes(java.util.Collections.emptyList());

                  if (modeElement.isJsonObject()) {
                     JsonObject modeObject = modeElement.getAsJsonObject();
                     if (modeObject.has("value")) {
                        String value = modeObject.get("value").getAsString();
                        if (modeSetting.modes.contains(value)) {
                           modeSetting.currentMode = value;
                           modeSetting.index = modeSetting.modes.indexOf(value);
                        }
                     }
                     if (modeObject.has("favorites") && modeObject.get("favorites").isJsonArray()) {
                        java.util.List<String> favorites = new java.util.ArrayList<>();
                        for (JsonElement favorite : modeObject.getAsJsonArray("favorites")) {
                           if (favorite.isJsonPrimitive()) favorites.add(favorite.getAsString());
                        }
                        modeSetting.setFavoriteModes(favorites);
                     }
                  } else {

                     String value = modeElement.getAsString();
                     if (modeSetting.modes.contains(value)) {
                        modeSetting.currentMode = value;
                        modeSetting.index = modeSetting.modes.indexOf(value);
                     }
                  }
                  String favoritesKey = key + "$favorites";
                  if (propertiesObject.has(favoritesKey)
                        && propertiesObject.get(favoritesKey).isJsonArray()) {
                     java.util.List<String> favorites = new java.util.ArrayList<>();
                     for (JsonElement favorite : propertiesObject.getAsJsonArray(favoritesKey)) {
                        if (favorite.isJsonPrimitive()) favorites.add(favorite.getAsString());
                     }
                     modeSetting.setFavoriteModes(favorites);
                  }
               } else if (set instanceof SliderSetting) {
                  ((SliderSetting)set).current = propertiesObject.get(key).getAsDouble();
               } else if (set instanceof RangeSliderSetting) {
                  if (propertiesObject.get(key).isJsonObject()) {
                     JsonObject rangeObject = propertiesObject.getAsJsonObject(key);
                     RangeSliderSetting range = (RangeSliderSetting)set;
                     if (rangeObject.has("from")) range.setFrom(rangeObject.get("from").getAsDouble());
                     if (rangeObject.has("to")) range.setTo(rangeObject.get("to").getAsDouble());
                  }
               } else if (set instanceof BindSettings) {
                  BindSettings bs = (BindSettings) set;
                  if (propertiesObject.get(key).isJsonObject()) {
                     JsonObject bindObject = propertiesObject.getAsJsonObject(key);
                     bs.key = bindObject.has("k") ? bindObject.get("k").getAsInt() : -1;
                  } else {
                     bs.key = propertiesObject.get(key).getAsInt();
                  }
               } else if (set instanceof StringSetting) {
                  ((StringSetting)set).set(propertiesObject.get(key).getAsString());
               } else if (set instanceof HueSetting) {
                  HueSetting hue = (HueSetting) set;
                  com.google.gson.JsonElement hueElement = propertiesObject.get(key);
                  if (hueElement.isJsonObject()) {

                     JsonObject hueObject = hueElement.getAsJsonObject();
                     if (hueObject.has("h")) hue.current = hueObject.get("h").getAsFloat();
                     if (hueObject.has("s")) hue.saturation = hueObject.get("s").getAsFloat();
                     if (hueObject.has("b")) hue.brightness = hueObject.get("b").getAsFloat();
                     if (hueObject.has("a")) hue.alpha = hueObject.get("a").getAsFloat();
                  } else {

                     hue.current = hueElement.getAsFloat();
                  }
               } else if (set instanceof MultiBooleanSetting) {
                  if (propertiesObject.get(key).isJsonObject()) {
                     JsonObject multiBoolObject = propertiesObject.getAsJsonObject(key);

                     for (BooleanSetting boolSetting : ((MultiBooleanSetting)set).settings) {
                        if (multiBoolObject.has(boolSetting.name)) {
                           boolSetting.set(multiBoolObject.get(boolSetting.name).getAsBoolean());
                        }
                     }
                  } else if (propertiesObject.get(key).isJsonPrimitive()) {
                     String legacyValue = propertiesObject.get(key).getAsString();
                     for (BooleanSetting boolSetting : ((MultiBooleanSetting)set).settings) {
                        boolSetting.set(boolSetting.name.equalsIgnoreCase(legacyValue));
                     }
                  }
                } else if (set instanceof ListSetting) {
                   String value = propertiesObject.get(key).getAsString();
                   ((ListSetting)set).selected = new ArrayList<>();
                   if (!value.isEmpty()) {
                      String[] split = value.split(",");

                      for (String s : split) {
                        if (((ListSetting)set).list.contains(s)) {
                           ((ListSetting)set).selected.add(s);
                        }
                     }
                  }
               } else if (set instanceof ThemeSetting) {
                  try {
                     Theme theme = Theme.valueOf(propertiesObject.get(key).getAsString());
                     ((ThemeSetting)set).set(theme);
                  } catch (IllegalArgumentException ignored) {
                  }
               }
            } catch (Exception ignored) {

            }
         }

         if (object.has("enable")) {
            this.setState(object.get("enable").getAsBoolean());
         }
      }
   }

   public int getBind() {
      return this.bind;
   }

   /**
    * Idempotent state change. A subclass callback that throws must not wedge the module:
    * enabling rolls back to disabled, disabling always unregisters the event handlers,
    * so the module can never stay "on" (still receiving events) after being switched off.
    */
   /** While true, setState only flips the flag + event registration (bot profile swaps). */
   public static volatile boolean PROFILE_SWAP_MODE;

   public void setState(boolean enable) {
      if (this.enable == enable) {
         return;
      }
      this.enable = enable;
      if (PROFILE_SWAP_MODE) {
         // Background-bot profile swap: lifecycle onEnable/onDisable resets (aura target,
         // attack timing, ...) must not run 20x/sec just to borrow another session's config.
         try {
            if (enable) {
               EventManager.register(this);
            } else {
               EventManager.unregister(this);
            }
         } catch (Throwable ignored) {
         }
         return;
      }
      try {
         if (enable) {
            this.onEnable();
         } else {
            this.onDisable();
         }
      } catch (Throwable error) {
         System.err.println("[RealClient] Module '" + this.name + "' failed to " + (enable ? "enable" : "disable") + ": " + error);
         error.printStackTrace();
         if (enable) {
            this.enable = false;
         }
         try {
            EventManager.unregister(this);
         } catch (Throwable ignored) {
         }
      }
   }

   public void setEnable(boolean enable) {
      this.setState(enable);
   }
}
