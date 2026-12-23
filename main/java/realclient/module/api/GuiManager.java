package realclient.module.api;

import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.EnumMap;
import java.util.Map;
import java.util.Properties;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import realclient.RealClient;
import realclient.module.Theme;
import realclient.utils.config.RealClientPaths;

@Environment(EnvType.CLIENT)
public class GuiManager {
   private static final String STATE_VERSION = "3";
   public static MinecraftClient mc = MinecraftClient.getInstance();
   private File file;
   private Theme currentTheme = Theme.Lavender;
   private Category currentCategory = Category.VISUALS;
   private Category lastModuleCategory = Category.COMBAT;
   private String currentModule = "";
   private String currentView = "category";

   private String completedSetupVersion = "";

   private String setupServerProfile = "FnTime";
   private float themeScroll = 0.0F;
   private float clientScroll = 0.0F;
   private float settingsScroll = 0.0F;
   private final Map<Category, Float> categoryScrolls = new EnumMap<>(Category.class);

   public GuiManager() {
   }

   GuiManager(File stateFile) {
      this.file = stateFile;
   }

   public void init() {
      if (this.file == null) {
         RealClientPaths.migrateLegacyLayout();
         this.file = RealClientPaths.guiStateFile();
      }

      try {
         if (!this.file.getParentFile().exists()) {
            this.file.getParentFile().mkdirs();
         }

         if (!this.file.exists()) {
            this.file.createNewFile();
            this.saveSettings();
         } else {
            this.readSettings();
         }
      } catch (Exception var2) {
         var2.printStackTrace();
      }
   }

   public void setGuiTheme(Theme theme) {
      this.currentTheme = theme;
      this.saveSettings();
   }

   public void setGuiCategory(Category category) {
      this.currentCategory = category;
      this.saveSettings();
   }

   public void saveGuiState(Category category, Map<Category, Float> scrolls) {
      if (category != null) {
         this.currentCategory = category;
      }

      if (scrolls != null) {
         this.categoryScrolls.clear();
         this.categoryScrolls.putAll(scrolls);
      }

      this.saveSettings();
   }

   public void saveGuiState(Category category, String moduleName, Map<Category, Float> scrolls) {
      this.saveGuiState(category, moduleName, scrolls, "category", 0.0F, 0.0F);
   }

   public void saveGuiState(Category category, String moduleName, Map<Category, Float> scrolls,
                            String view, float themeScroll, float clientScroll) {
      this.saveGuiState(category, moduleName, scrolls, view,
              themeScroll, clientScroll, 0.0F);
   }

   public void saveGuiState(Category category, String moduleName, Map<Category, Float> scrolls,
                            String view, float themeScroll, float clientScroll,
                            float settingsScroll) {
      this.saveGuiState(category, this.lastModuleCategory, moduleName, scrolls,
              view, themeScroll, clientScroll, settingsScroll);
   }

   public void saveGuiState(Category category, Category lastModuleCategory,
                            String moduleName, Map<Category, Float> scrolls,
                            String view, float themeScroll, float clientScroll,
                            float settingsScroll) {
      if (moduleName != null) {
         this.currentModule = moduleName;
      } else {
         this.currentModule = "";
      }
      if (lastModuleCategory != null && lastModuleCategory != Category.DISPLAY) {
         this.lastModuleCategory = lastModuleCategory;
      }
      this.currentView = normalizeView(view);
      this.themeScroll = themeScroll;
      this.clientScroll = clientScroll;
      this.settingsScroll = settingsScroll;
      this.saveGuiState(category, scrolls);
   }

   public void setCurrentModule(String moduleName) {
      this.currentModule = moduleName != null ? moduleName : "";
      this.saveSettings();
   }

   public String getCurrentModule() {
      return this.currentModule;
   }

   public String getCurrentView() {
      return this.currentView;
   }

   public float getThemeScroll() {
      return this.themeScroll;
   }

   public float getClientScroll() {
      return this.clientScroll;
   }

   public float getSettingsScroll() {
      return this.settingsScroll;
   }

   public boolean shouldShowSetup(String version) {
      return version != null && !version.equals(this.completedSetupVersion);
   }

   public void markSetupCompleted(String version) {
      this.completedSetupVersion = version == null ? "" : version;
      this.saveSettings();
   }

   public String getSetupServerProfile() {
      return this.setupServerProfile;
   }

   public void setSetupServerProfile(String profile) {
      this.setupServerProfile = profile == null || profile.isBlank() ? "FnTime" : profile;
      this.saveSettings();
   }

   public Theme getCurrentTheme() {
      return this.currentTheme;
   }

   public Category getCurrentCategory() {
      return this.currentCategory;
   }

   public Category getLastModuleCategory() {
      return this.lastModuleCategory;
   }

   public float getCategoryScroll(Category category) {
      if (category == null) {
         return 0.0F;
      }

      return this.categoryScrolls.getOrDefault(category, 0.0F);
   }

   private synchronized void saveSettings() {
      File parent = this.file.getParentFile();
      File temporary = null;
      try {
         if (parent != null) parent.mkdirs();
         temporary = File.createTempFile(this.file.getName() + ".", ".tmp", parent);
         try (FileWriter writer = new FileWriter(temporary)) {
            Properties props = new Properties();
            props.setProperty("state.version", STATE_VERSION);
            props.setProperty("theme", this.currentTheme.name());
            props.setProperty("category", this.currentCategory.name());
            props.setProperty("category.modules", this.lastModuleCategory.name());
            props.setProperty("module", this.currentModule != null ? this.currentModule : "");
            props.setProperty("view", this.currentView);
            props.setProperty("setup.completed", this.completedSetupVersion);
            props.setProperty("setup.serverProfile", this.setupServerProfile);
            props.setProperty("scroll.theme", Float.toString(this.themeScroll));
            props.setProperty("scroll.client", Float.toString(this.clientScroll));
            props.setProperty("scroll.settings", Float.toString(this.settingsScroll));
            for (Category category : Category.values()) {
               props.setProperty("scroll." + category.name(), Float.toString(this.getCategoryScroll(category)));
            }
            props.store(writer, "GUI Settings");
         }
         try {
            Files.move(temporary.toPath(), this.file.toPath(),
                    StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
         } catch (AtomicMoveNotSupportedException ignored) {
            Files.move(temporary.toPath(), this.file.toPath(),
                    StandardCopyOption.REPLACE_EXISTING);
         }
      } catch (IOException var6) {
         var6.printStackTrace();
      } finally {
         if (temporary != null) {
            try {
               Files.deleteIfExists(temporary.toPath());
            } catch (IOException ignored) {
            }
         }
      }
   }

   private void readSettings() {
      try (FileReader reader = new FileReader(this.file)) {
         Properties props = new Properties();
         props.load(reader);
         String stateVersion = props.getProperty("state.version", "");
         boolean reliableModuleState = "2".equals(stateVersion)
                 || STATE_VERSION.equals(stateVersion);
         this.currentTheme = readEnum(
                 Theme.class, props.getProperty("theme"), Theme.Lavender);
         this.currentCategory = readEnum(
                 Category.class, props.getProperty("category"), Category.VISUALS);
         Category fallbackModuleCategory = this.currentCategory == Category.DISPLAY
                 ? Category.COMBAT : this.currentCategory;
         this.lastModuleCategory = readEnum(
                 Category.class,
                 props.getProperty("category.modules"),
                 fallbackModuleCategory);
         if (this.lastModuleCategory == Category.DISPLAY) {
            this.lastModuleCategory = fallbackModuleCategory;
         }
         this.currentModule = reliableModuleState
                 ? props.getProperty("module", "")
                 : "";
         this.currentView = normalizeView(props.getProperty("view", "category"));
         this.completedSetupVersion = props.getProperty("setup.completed", "");
         this.setupServerProfile = props.getProperty("setup.serverProfile", "FnTime");
         this.themeScroll = readFloat(props, "scroll.theme");
         this.clientScroll = readFloat(props, "scroll.client");
         this.settingsScroll = reliableModuleState
                 ? readFloat(props, "scroll.settings")
                 : 0.0F;
         this.categoryScrolls.clear();
         for (Category category : Category.values()) {
            String scrollValue = props.getProperty("scroll." + category.name());
            if (scrollValue != null) {
               this.categoryScrolls.put(category, parseFloat(scrollValue));
            }
         }
      } catch (IOException var6) {
         var6.printStackTrace();
      }
   }

   private static float readFloat(Properties props, String key) {
      return parseFloat(props.getProperty(key, "0"));
   }

   private static float parseFloat(String value) {
      try {
         float parsed = Float.parseFloat(value);
         return Float.isFinite(parsed) ? parsed : 0.0F;
      } catch (NumberFormatException ignored) {
         return 0.0F;
      }
   }

   private static <E extends Enum<E>> E readEnum(
           Class<E> type, String value, E fallback) {
      if (value == null) return fallback;
      try {
         return Enum.valueOf(type, value);
      } catch (IllegalArgumentException ignored) {
         return fallback;
      }
   }

   private static String normalizeView(String view) {
      if (view == null) return "category";
      return switch (view) {
         case "theme", "client" -> view;
         default -> "category";
      };
   }
}
