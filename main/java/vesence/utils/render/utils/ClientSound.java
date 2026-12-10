package vesence.utils.render.utils;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import vesence.module.api.setting.Setting;
import vesence.module.api.setting.impl.ModeSetting;
import vesence.module.api.setting.impl.SliderSetting;

import java.time.LocalTime;

@Environment(EnvType.CLIENT)
public final class ClientSound {
   private static final String MODERN = "\u0421\u043e\u0432\u0440\u0435\u043c\u0435\u043d\u043d\u044b\u0439";
   private static final String CLASSIC = "\u041a\u043b\u0430\u0441\u0441\u0438\u0447\u0435\u0441\u043a\u0438\u0439";
   private static final String ALTERNATIVE = "\u0410\u043b\u044c\u0442\u0435\u0440\u043d\u0430\u0442\u0438\u0432\u043d\u044b\u0439";

   private static final String CLICK = "\u0429\u0435\u043b\u0447\u043e\u043a";
   private static final String TYPING = "\u041f\u0435\u0447\u0430\u0442\u0430\u043d\u0438\u0435";
   private static final String TEXT_TYPING = "\u041e\u0431\u044b\u0447\u043d\u044b\u0439 \u0432\u0432\u043e\u0434";
   private static final String SLIDE = "\u0421\u043a\u043e\u043b\u044c\u0436\u0435\u043d\u0438\u0435";
   private static final String CATEGORY = "\u0421\u043c\u0435\u043d\u0430 \u043a\u0430\u0442\u0435\u0433\u043e\u0440\u0438\u0438";
   private static final String NO_SETTINGS = "\u041f\u0443\u0441\u0442\u044b\u0435 \u043d\u0430\u0441\u0442\u0440\u043e\u0439\u043a\u0438";
   private static final String OPEN_PANEL = "\u041e\u0442\u043a\u0440\u044b\u0442\u0438\u0435 \u043f\u0430\u043d\u0435\u043b\u0438";
   private static final String CLOSE_PANEL = "\u0417\u0430\u043a\u0440\u044b\u0442\u0438\u0435 \u043f\u0430\u043d\u0435\u043b\u0438";
   private static final String SWITCH_LEFT = "\u041b\u0438\u0441\u0442\u0430\u043d\u0438\u0435 \u0432\u043b\u0435\u0432\u043e";
   private static final String SWITCH_RIGHT = "\u041b\u0438\u0441\u0442\u0430\u043d\u0438\u0435 \u0432\u043f\u0440\u0430\u0432\u043e";
   private static final String GUI_OPEN = "\u041e\u0442\u043a\u0440\u044b\u0442\u0438\u0435 Click GUI";
   private static final String GUI_CLOSE = "\u0417\u0430\u043a\u0440\u044b\u0442\u0438\u0435 Click GUI";
   private static final String ACCOUNT_SWITCH = "\u0421\u043c\u0435\u043d\u0430 \u0430\u043a\u043a\u0430\u0443\u043d\u0442\u0430";
   private static final String GUI_CATEGORY_SELECT = "\u0412\u044b\u0431\u043e\u0440 \u043a\u0430\u0442\u0435\u0433\u043e\u0440\u0438\u0438 GUI";
   private static final String MORNING = "\u0414\u043e\u0431\u0440\u043e\u0435 \u0443\u0442\u0440\u043e";
   private static final String DAY = "\u0414\u043e\u0431\u0440\u044b\u0439 \u0434\u0435\u043d\u044c";
   private static final String EVENING = "\u0414\u043e\u0431\u0440\u044b\u0439 \u0432\u0435\u0447\u0435\u0440";
   private static final String AUTO_GREETING = "\u041f\u043e \u0432\u0440\u0435\u043c\u0435\u043d\u0438";
   private static final String NONE = "\u0411\u0435\u0437 \u0437\u0432\u0443\u043a\u0430";

   public static final ModeSetting moduleSound = new ModeSetting(
         "\u0412\u043a\u043b\u044e\u0447\u0435\u043d\u0438\u0435 \u0438 \u0432\u044b\u043a\u043b\u044e\u0447\u0435\u043d\u0438\u0435 \u043c\u043e\u0434\u0443\u043b\u0435\u0439",
         MODERN,
         MODERN,
         CLASSIC,
         ALTERNATIVE,
         "Тип 1", "Тип 2", "Тип 3", "Тип 4", "Тип 5",
         "Тип 6", "Тип 7", "Тип 8", "Тип 9", "Тип 10",
         NONE
   );

   public static final SliderSetting moduleSoundVolume = new SliderSetting(
         "\u0413\u0440\u043e\u043c\u043a\u043e\u0441\u0442\u044c \u0437\u0432\u0443\u043a\u0430",
         1.0,
         0.0,
         1.0,
         0.05
   );

   public static final SliderSetting moduleSoundPitch = new SliderSetting(
         "\u0412\u044b\u0441\u043e\u0442\u0430 \u0437\u0432\u0443\u043a\u0430",
         1.0,
         0.5,
         2.0,
         0.05
   ).hidden(() -> moduleSound.is(NONE));

   private static final String EL_SEARCH = "Поиск";
   private static final String EL_TYPING = "Ввод и кнопки";
   private static final String EL_SLIDER = "Ползунки";
   private static final String EL_CATEGORY = "Категории";
   private static final String EL_SETTINGS_OPEN = "Настройки: открытие";
   private static final String EL_SETTINGS_CLOSE = "Настройки: закрытие";
   private static final String EL_EMPTY = "Пустой модуль";
   private static final String EL_GUI_OPEN = "Меню: открытие";
   private static final String EL_GUI_CLOSE = "Меню: закрытие";
   private static final String EL_ACCOUNT = "Смена аккаунта";
   private static final String EL_GREETING = "Приветствие";

   /** Pick an interface sound here; only its own sound and volume are shown below (no long lists). */
   public static final ModeSetting element = new ModeSetting("Звук интерфейса", EL_TYPING,
         EL_TYPING, EL_SEARCH, EL_SLIDER, EL_CATEGORY, EL_SETTINGS_OPEN, EL_SETTINGS_CLOSE, EL_EMPTY,
         EL_GUI_OPEN, EL_GUI_CLOSE, EL_ACCOUNT, EL_GREETING);

   private static final java.util.Map<String, SliderSetting> ELEMENT_VOLUME = new java.util.HashMap<>();

   public static final ModeSetting searchTypingSound = uiSound(EL_SEARCH, "searchtyping", TYPING);
   public static final ModeSetting typingSound = uiSound(EL_TYPING, "typing", TEXT_TYPING);
   public static final ModeSetting sliderSound = uiSound(EL_SLIDER, "slider", SLIDE);
   public static final ModeSetting switchCategorySound = uiSound(EL_CATEGORY, "switchcategory", CATEGORY);
   public static final ModeSetting moduleSettingsOpenSound = uiSound(EL_SETTINGS_OPEN, "module_settings_open", OPEN_PANEL);
   public static final ModeSetting moduleSettingsCloseSound = uiSound(EL_SETTINGS_CLOSE, "module_settings_close", CLOSE_PANEL);
   public static final ModeSetting noSettingsSound = uiSound(EL_EMPTY, "no-settings", NO_SETTINGS);
   public static final ModeSetting clickGuiOpenSound = uiSound(EL_GUI_OPEN, "gui_open", NONE);
   public static final ModeSetting clickGuiCloseSound = uiSound(EL_GUI_CLOSE, "gui_close", NONE);
   public static final ModeSetting accountSwitchSound = uiSound(EL_ACCOUNT, "accountswitch", ACCOUNT_SWITCH);
   public static final ModeSetting menuGreetingSound = greetingSound();

   /** Sound + volume settings of every element, in display order. */
   public static Setting<?>[] elementSettings() {
      return new Setting<?>[] {
            searchTypingSound, ELEMENT_VOLUME.get("searchtyping"),
            typingSound, ELEMENT_VOLUME.get("typing"),
            sliderSound, ELEMENT_VOLUME.get("slider"),
            switchCategorySound, ELEMENT_VOLUME.get("switchcategory"),
            moduleSettingsOpenSound, ELEMENT_VOLUME.get("module_settings_open"),
            moduleSettingsCloseSound, ELEMENT_VOLUME.get("module_settings_close"),
            noSettingsSound, ELEMENT_VOLUME.get("no-settings"),
            clickGuiOpenSound, ELEMENT_VOLUME.get("gui_open"),
            clickGuiCloseSound, ELEMENT_VOLUME.get("gui_close"),
            accountSwitchSound, ELEMENT_VOLUME.get("accountswitch"),
            menuGreetingSound, ELEMENT_VOLUME.get("menu_greeting")
      };
   }

   public static float elementVolume(String trigger) {
      SliderSetting volume = ELEMENT_VOLUME.get(trigger);
      return volume == null ? 1.0F : volume.get().floatValue();
   }

   private static final String PRESET_STANDARD = "Стандарт";
   private static final String PRESET_CLASSIC = "Классика";
   private static final String PRESET_ALT = "Альтернатива";
   private static final String PRESET_SOFT = "Мягкий";
   private static final String PRESET_MINIMAL = "Минимал";
   private static final String PRESET_OFF = "Тишина";

   /** One choice sets the module on/off sound, pitch and every interface sound with its volume. */
   public static final ModeSetting preset = new ModeSetting("Пресет звуков", PRESET_STANDARD,
         PRESET_STANDARD, PRESET_CLASSIC, PRESET_ALT, PRESET_SOFT, PRESET_MINIMAL, PRESET_OFF);
   private static String appliedPreset;

   /** Applies the picked preset: on the first call (start of the game) and whenever the choice changes. */
   public static void tickPreset() {
      String current = preset.get();
      if (current.equals(appliedPreset)) return;
      appliedPreset = current;
      switch (current) {
         case PRESET_STANDARD -> apply(MODERN, 1.0, 1.0,
               TEXT_TYPING, 0.6, TYPING, 0.6, SLIDE, 0.5, CATEGORY, 0.6, OPEN_PANEL, 0.5, CLOSE_PANEL, 0.5,
               NO_SETTINGS, 0.5, NONE, NONE, ACCOUNT_SWITCH, 0.8, AUTO_GREETING, 0.8);
         case PRESET_CLASSIC -> apply(CLASSIC, 1.0, 1.0,
               CLICK, 0.6, CLICK, 0.5, SLIDE, 0.4, CLICK, 0.5, OPEN_PANEL, 0.45, CLOSE_PANEL, 0.45,
               NO_SETTINGS, 0.45, NONE, NONE, ACCOUNT_SWITCH, 0.8, AUTO_GREETING, 0.8);
         case PRESET_ALT -> apply(ALTERNATIVE, 1.0, 1.1,
               TEXT_TYPING, 0.7, TYPING, 0.7, SLIDE, 0.6, CATEGORY, 0.7, OPEN_PANEL, 0.6, CLOSE_PANEL, 0.6,
               NO_SETTINGS, 0.6, GUI_OPEN, GUI_CLOSE, ACCOUNT_SWITCH, 0.8, AUTO_GREETING, 0.8);
         case PRESET_SOFT -> apply(MODERN, 0.45, 0.9,
               TEXT_TYPING, 0.25, TYPING, 0.25, SLIDE, 0.25, CATEGORY, 0.25, OPEN_PANEL, 0.25, CLOSE_PANEL, 0.25,
               NO_SETTINGS, 0.25, NONE, NONE, ACCOUNT_SWITCH, 0.4, AUTO_GREETING, 0.4);
         case PRESET_MINIMAL -> apply(MODERN, 0.8, 1.0,
               CLICK, 0.3, NONE, 0.0, NONE, 0.0, NONE, 0.0, NONE, 0.0, NONE, 0.0,
               NONE, 0.0, NONE, NONE, ACCOUNT_SWITCH, 0.6, NONE, 0.0);
         case PRESET_OFF -> apply(NONE, 0.0, 1.0,
               NONE, 0.0, NONE, 0.0, NONE, 0.0, NONE, 0.0, NONE, 0.0, NONE, 0.0,
               NONE, 0.0, NONE, NONE, NONE, 0.0, NONE, 0.0);
         default -> { }
      }
   }

   private static void setMode(ModeSetting setting, String value) {
      int i = setting.modes.indexOf(value);
      if (i < 0) return;
      setting.currentMode = value;
      setting.index = i;
   }

   private static void vol(String trigger, double value) {
      SliderSetting slider = ELEMENT_VOLUME.get(trigger);
      if (slider != null) slider.setValue(value);
   }

   /** sound + volume pairs in the order: typing, search, slider, category, settings open, settings close, empty module. */
   private static void apply(String modules, double volume, double pitch,
                             String typing, double typingVol, String search, double searchVol,
                             String slider, double sliderVol, String category, double categoryVol,
                             String settingsOpen, double openVol, String settingsClose, double closeVol,
                             String empty, double emptyVol, String guiOpen, String guiClose,
                             String account, double accountVol, String greeting, double greetingVol) {
      setMode(moduleSound, modules);
      moduleSoundVolume.setValue(volume);
      moduleSoundPitch.setValue(pitch);
      setMode(typingSound, typing);               vol("typing", typingVol);
      setMode(searchTypingSound, search);         vol("searchtyping", searchVol);
      setMode(sliderSound, slider);               vol("slider", sliderVol);
      setMode(switchCategorySound, category);     vol("switchcategory", categoryVol);
      setMode(moduleSettingsOpenSound, settingsOpen);   vol("module_settings_open", openVol);
      setMode(moduleSettingsCloseSound, settingsClose); vol("module_settings_close", closeVol);
      setMode(noSettingsSound, empty);            vol("no-settings", emptyVol);
      setMode(clickGuiOpenSound, guiOpen);        vol("gui_open", 0.5);
      setMode(clickGuiCloseSound, guiClose);      vol("gui_close", 0.5);
      setMode(accountSwitchSound, account);       vol("accountswitch", accountVol);
      setMode(menuGreetingSound, greeting);       vol("menu_greeting", greetingVol);
   }

   private ClientSound() {
   }

   /** Set while a whole config/profile is switched, so hundreds of modules do not beep at once. */
   public static boolean suppressModuleToggle;

   public static void playModuleToggle(boolean enabled) {
      if (suppressModuleToggle) return;
      tickPreset();
      MinecraftClient client = MinecraftClient.getInstance();
      if (client == null || client.player == null) {
         return;
      }

      String sound = enabled ? resolveEnableSound() : resolveDisableSound();
      if (sound == null) {
         return;
      }

      SoundUtil.playUi(sound, 1.0F,
            moduleSoundPitch.get().floatValue(), 20L);
   }

   public static float getClientVolume() {
      return moduleSoundVolume.get().floatValue();
   }

   public static String resolveUiSound(String trigger) {
      tickPreset();
      ModeSetting selected = switch (trigger) {
         case "searchtyping" -> searchTypingSound;
         case "typing" -> typingSound;
         case "slider" -> sliderSound;
         case "switchcategory" -> switchCategorySound;
         case "module_settings_open" -> moduleSettingsOpenSound;
         case "module_settings_close" -> moduleSettingsCloseSound;
         case "no-settings" -> noSettingsSound;
         case "gui_open" -> clickGuiOpenSound;
         case "gui_close" -> clickGuiCloseSound;
         case "accountswitch" -> accountSwitchSound;
         case "menu_greeting" -> menuGreetingSound;
         default -> null;
      };
      return selected == null ? trigger : soundId(selected.get());
   }

   /** Astralix client sound packs: {enable, disable} wav under assets/vesence/sounds/astralix. */
   private static String[] astralixPair() {
      String m = moduleSound.get();
      if (m == null || !m.startsWith("Тип ")) return null;
      return switch (m) {
         case "Тип 1" -> new String[]{"sound_1", "sound_1"};
         case "Тип 2" -> new String[]{"sound_2", "sound_2"};
         case "Тип 3" -> new String[]{"sound_3", "sound_3"};
         case "Тип 4" -> new String[]{"sound_4", "sound_4"};
         case "Тип 5" -> new String[]{"sound_5", "sound_5"};
         case "Тип 6" -> new String[]{"sound_6", "sound_6"};
         case "Тип 7" -> new String[]{"tone_enable", "tone_disable"};
         case "Тип 8" -> new String[]{"guiboolean_enable", "guiboolean_disable"};
         case "Тип 9" -> new String[]{"gui_boolean3_enable", "gui_boolean3_disable"};
         case "Тип 10" -> new String[]{"tone_enable", "tone_disable"};
         default -> null;
      };
   }

   private static String resolveEnableSound() {
      String[] pair = astralixPair();
      if (pair != null) {
         return "raw:astralix/" + pair[0];
      }
      if (moduleSound.is(MODERN)) {
         return "module_enable";
      }
      if (moduleSound.is(CLASSIC)) {
         return "on";
      }
      if (moduleSound.is(ALTERNATIVE)) {
         return "module_enable_type2";
      }
      return null;
   }

   private static String resolveDisableSound() {
      String[] pair = astralixPair();
      if (pair != null) {
         return "raw:astralix/" + pair[1];
      }
      if (moduleSound.is(MODERN)) {
         return "module_disable";
      }
      if (moduleSound.is(CLASSIC)) {
         return "off";
      }
      if (moduleSound.is(ALTERNATIVE)) {
         return "module_disable_type2";
      }
      return null;
   }

   private static ModeSetting uiSound(String label, String trigger, String defaultSound) {
      ModeSetting sound = new ModeSetting(label, defaultSound,
            CLICK, TYPING, TEXT_TYPING, SLIDE, CATEGORY, NO_SETTINGS,
            OPEN_PANEL, CLOSE_PANEL, GUI_OPEN, GUI_CLOSE, ACCOUNT_SWITCH, NONE)
            .hidden(() -> !element.is(label));
      registerVolume(label, trigger);
      return sound;
   }

   private static void registerVolume(String label, String trigger) {
      ELEMENT_VOLUME.put(trigger, new SliderSetting("Громкость: " + label, 1.0, 0.0, 1.0, 0.05)
            .hidden(() -> !element.is(label)));
   }

   private static ModeSetting greetingSound() {
      registerVolume(EL_GREETING, "menu_greeting");
      return new ModeSetting(EL_GREETING, AUTO_GREETING,
            AUTO_GREETING, MORNING, DAY, EVENING, NONE).hidden(() -> !element.is(EL_GREETING));
   }

   private static String soundId(String soundName) {
      return switch (soundName) {
         case CLICK -> "buttonclick";
         case TYPING -> "searchtyping";
         case TEXT_TYPING -> "typing";
         case SLIDE -> "slider";
         case CATEGORY -> "switchcategory";
         case NO_SETTINGS -> "raw:clickgui/no-settings";
         case OPEN_PANEL -> "raw:clickgui/settings-open";
         case CLOSE_PANEL -> "raw:clickgui/settings-close";
         case SWITCH_LEFT -> "raw:clickgui/switch-left";
         case SWITCH_RIGHT -> "raw:clickgui/switch-right";
         case GUI_OPEN -> "raw:clickgui/open-gui";
         case GUI_CLOSE -> "raw:clickgui/close-gui";
         case GUI_CATEGORY_SELECT -> "raw:clickgui/guicategory_select";
         case ACCOUNT_SWITCH -> "raw:accountswitch";
         case MORNING -> "greeting_morning";
         case DAY -> "greeting_day";
         case EVENING -> "greeting_evening";
         case AUTO_GREETING -> greetingForCurrentTime();
         default -> null;
      };
   }

   private static String greetingForCurrentTime() {
      int hour = LocalTime.now().getHour();
      if (hour >= 5 && hour < 12) {
         return "greeting_morning";
      }
      if (hour >= 12 && hour < 18) {
         return "greeting_day";
      }
      return "greeting_evening";
   }
}
