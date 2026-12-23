package realclient.utils.cfg;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import org.apache.commons.io.FilenameUtils;
import ru.fruzz.xtzprotect.sdk.annotations.Exclude;
import ru.fruzz.xtzprotect.sdk.annotations.Native;
import realclient.RealClient;
import realclient.utils.config.RealClientPaths;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;

@Environment(EnvType.CLIENT)
@Native
public final class ConfigManager extends Manager<Config> {
   private static final Gson PRETTY_GSON = new GsonBuilder().setPrettyPrinting().create();
   private static final String OS = System.getProperty("os.name").toLowerCase();
   private static final boolean IS_WINDOWS = OS.contains("win");
   private static final boolean IS_LINUX = OS.contains("nix") || OS.contains("nux") || OS.contains("aix");
   public static final File configDirectory = getConfigDirectory();
   private static final ArrayList<Config> loadedConfigs = new ArrayList<>();

   private static File getConfigDirectory() {
      return RealClientPaths.cheatConfigsDirectory();
   }

   public ConfigManager() {
      RealClientPaths.migrateLegacyLayout();
      this.setContents(loadConfigs());
      configDirectory.mkdirs();
   }

    @Exclude
   private static ArrayList<Config> loadConfigs() {
      File[] files = configDirectory.listFiles();
      if (files != null) {
         for (File file : files) {
            if (FilenameUtils.getExtension(file.getName()).equals("json")) {
               loadedConfigs.add(new Config(FilenameUtils.removeExtension(file.getName())));
            }
         }
      }

      return loadedConfigs;
   }

   public static ArrayList<Config> getLoadedConfigs() {
      return loadedConfigs;
   }

   public void load() {
      if (!configDirectory.exists()) {
         configDirectory.mkdirs();
      }

      if (configDirectory != null) {
         File[] files = configDirectory.listFiles(fx -> !fx.isDirectory() && FilenameUtils.getExtension(fx.getName()).equals("json"));

         for (File f : files) {
            String configName = FilenameUtils.removeExtension(f.getName()).replace(" ", "");

            if (findConfig(configName) == null) {
               Config config = new Config(configName);
               loadedConfigs.add(config);
            }
         }
      }
   }

    @Exclude
   public boolean loadConfig(String configName) {
      if (configName == null) {
         return false;
      } else {
         Config config = this.findConfig(configName);
         if (config == null) {
            return false;
         } else {
            boolean applied = false;
            beginConfigApply();
            try {
               boolean var6;
               try (FileReader reader = new FileReader(config.getFile())) {
                  JsonParser parser = new JsonParser();
                  JsonObject object = (JsonObject)parser.parse(reader);
                  config.load(object);
                  realclient.wonderful.runtime.WonderfulRuntime.getInstance().enforceConflictsNow();
                  var6 = true;
                  applied = true;
               }

               return var6;
            } catch (IOException var9) {
               return false;
            } catch (Exception var10) {

               System.err.println("[RealClient] Failed to parse config '" + configName + "': " + var10.getMessage());
               backupCorruptConfig(config.getFile());
               return false;
            } finally {
               finishConfigApply(applied);
            }
         }
      }
   }

    @Exclude
   public synchronized boolean saveConfig(String configName) {
      if (configName == null) {
         return false;
      } else {
         Config config;
         if ((config = this.findConfig(configName)) == null) {
            Config newConfig = config = new Config(configName);
            this.getContents().add(newConfig);
         }

         return writeJson(config.getFile(), config.save());
      }
   }

   private static boolean writeJson(File target, JsonObject object) {
      String contentPrettyPrint = PRETTY_GSON.toJson(object);
      try {
         File parent = target.getParentFile();
         if (parent != null) {
            parent.mkdirs();
         }
         File temporary = File.createTempFile(target.getName() + ".", ".tmp", parent);
         try (FileWriter writer = new FileWriter(temporary)) {
            writer.write(contentPrettyPrint);
         }
         try {
            Files.move(temporary.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING);
         } catch (AtomicMoveNotSupportedException ignored) {
            Files.move(temporary.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
         }
         return true;
      } catch (IOException var9) {
         return false;
      }
   }

   /**
    * While a bot is on screen its module states go to its own profile. The global config still gets
    * the shared UI state (HUD positions, themes), with the main account's modules so a bot's settings
    * can never leak into it.
    */
   private void persistGlobalStateForBot(realclient.bots.BotManager bots) {
      Config config = findConfig("default");
      if (config == null) return;
      JsonObject object;
      JsonObject mainProfile = bots.main().profile();
      if (mainProfile == null) {
         object = config.save();
      } else {
         object = config.saveGlobalState();
         object.add("Features", mainProfile.deepCopy());
      }
      writeJson(config.getFile(), object);
   }

   private static void backupCorruptConfig(File file) {
      if (file == null || !file.isFile()) {
         return;
      }
      File backup = new File(file.getParentFile(), file.getName() + ".corrupt-" + System.currentTimeMillis() + ".bak");
      try {
         Files.copy(file.toPath(), backup.toPath(), StandardCopyOption.COPY_ATTRIBUTES);
      } catch (IOException ignored) {
      }
   }

   public Config findConfig(String configName) {
      if (configName == null) {
         return null;
      } else {
         for (Config config : this.getContents()) {
            if (config.getName().equalsIgnoreCase(configName)) {
               return config;
            }
         }

         return new File(configDirectory, configName + ".json").exists() ? new Config(configName) : null;
      }
   }

   public boolean deleteConfig(String configName) {
      if (configName == null) {
         return false;
      } else {
         Config config;
         if ((config = this.findConfig(configName)) == null) {
            return false;
         } else {
            File f = config.getFile();
            this.getContents().remove(config);
            return f.exists() && f.delete();
         }
      }
   }

   private final Object autoSaveLock = new Object();
   private boolean autoSaveRequested;
   private boolean autoSaveWorkerRunning;
   private int configApplyDepth;
   private boolean autoSaveDeferredDuringApply;

    @Exclude
   public void autoSave() {
      if (RealClient.get == null || RealClient.get.configManager != this) return;
      // Mid-switch the live modules still belong to the session being left: capturing now
      // would write that config into the incoming bot's profile (the 2nd-bot bug).
      realclient.bots.BotManager switchingCheck = realclient.bots.BotManager.peek();
      if (switchingCheck != null && switchingCheck.isSwitching()) return;

      // While a bot is on screen its settings belong to that bot's own profile. Writing them
      // into the main config is what used to leak one bot's configuration into another.
      realclient.bots.BotManager bots = realclient.bots.BotManager.peek();
      if (bots != null && bots.hasNonMainForeground()) {
         // Half-applied profile: saving now would store the intermediate state.
         if (bots.isApplyingProfile()) return;
         bots.captureForegroundProfile();
         persistGlobalStateForBot(bots);
         return;
      }

      boolean startWorker = false;
      synchronized (autoSaveLock) {
         if (configApplyDepth > 0) {
            autoSaveDeferredDuringApply = true;
            return;
         }
         autoSaveRequested = true;
         if (!autoSaveWorkerRunning) {
            autoSaveWorkerRunning = true;
            startWorker = true;
         }
      }

      if (startWorker) {
         Thread saveThread = new Thread(this::drainAutoSaveRequests, "realclient-autosave");
         saveThread.setDaemon(true);
         saveThread.start();
      }
   }

   public synchronized JsonObject exportCurrentConfig() {
      return new Config("cloud-snapshot", false).save();
   }

    @Exclude
   public boolean loadConfig(JsonObject object, String sourceName) {
      if (object == null || !object.has("Features")
              || !object.get("Features").isJsonObject()) {
         return false;
      }

      boolean applied = false;
      beginConfigApply();
      try {
         String safeSource = sourceName == null || sourceName.isBlank()
                 ? "cloud" : sourceName;
         new Config(safeSource, false).load(object.deepCopy());
         realclient.wonderful.runtime.WonderfulRuntime.getInstance().enforceConflictsNow();
         applied = true;
         return true;
      } catch (Exception failure) {
         System.err.println("[RealClient] Failed to apply cloud config '"
                 + sourceName + "': " + failure.getMessage());
         return false;
      } finally {
         finishConfigApply(applied);
      }
   }

   public synchronized String saveDownloadedConfig(
           String cloudId, String preferredName, JsonObject object) {
      if (cloudId == null || !cloudId.matches("[A-Za-z0-9_-]{1,80}")
              || object == null || !object.has("Features")
              || !object.get("Features").isJsonObject()) {
         return null;
      }

      configDirectory.mkdirs();
      File target = findDownloadedCloudFile(cloudId);
      if (target == null) {
         String baseName = "Cloud_" + safeConfigFileName(preferredName);
         target = new File(configDirectory, baseName + ".json");
         int suffix = 2;
         while (target.exists()) {
            target = new File(configDirectory,
                    baseName + "_" + suffix++ + ".json");
         }
      }

      JsonObject stored = object.deepCopy();
      JsonObject metadata = new JsonObject();
      metadata.addProperty("id", cloudId);
      metadata.addProperty("downloadedAt",
              java.time.Instant.now().toString());
      stored.add("CloudMeta", metadata);

      try {
         File temporary = File.createTempFile(
                 target.getName() + ".", ".tmp", configDirectory);
         Files.writeString(temporary.toPath(),
                 PRETTY_GSON.toJson(stored), StandardCharsets.UTF_8);
         try {
            Files.move(temporary.toPath(), target.toPath(),
                    StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING);
         } catch (AtomicMoveNotSupportedException ignored) {
            Files.move(temporary.toPath(), target.toPath(),
                    StandardCopyOption.REPLACE_EXISTING);
         }

         String localName = FilenameUtils.removeExtension(target.getName());
         boolean registered = this.getContents().stream()
                 .anyMatch(config ->
                         config.getName().equalsIgnoreCase(localName));
         if (!registered) {
            this.getContents().add(new Config(localName));
         }
         return localName;
      } catch (IOException failure) {
         System.err.println("[RealClient] Failed to save downloaded cloud config: "
                 + failure.getMessage());
         return null;
      }
   }

    @Exclude
   private static File findDownloadedCloudFile(String cloudId) {
      File[] files = configDirectory.listFiles(file ->
              file.isFile() && file.getName().toLowerCase()
                      .endsWith(".json"));
      if (files == null) return null;
      for (File file : files) {
         try (FileReader reader = new FileReader(
                 file, StandardCharsets.UTF_8)) {
            JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();
            if (!root.has("CloudMeta")
                    || !root.get("CloudMeta").isJsonObject()) continue;
            JsonObject metadata = root.getAsJsonObject("CloudMeta");
            if (metadata.has("id")
                    && cloudId.equals(metadata.get("id").getAsString())) {
               return file;
            }
         } catch (Exception ignored) {
         }
      }
      return null;
   }

    @Exclude
   private static String safeConfigFileName(String value) {
      String safe = value == null ? "Config" : value.trim();
      safe = safe.replaceAll("[<>:\"/\\\\|?*\\p{Cntrl}]", "_")
              .replaceAll("\\s+", "_")
              .replaceAll("_+", "_")
              .replaceAll("^[. _]+|[. _]+$", "");
      if (safe.isBlank()) safe = "Config";
      if (safe.length() > 48) safe = safe.substring(0, 48);
      return safe;
   }

    @Exclude
   private void beginConfigApply() {
      synchronized (autoSaveLock) {
         configApplyDepth++;
      }
   }

    @Exclude
   private void finishConfigApply(boolean successful) {
      boolean saveResolvedState = false;
      synchronized (autoSaveLock) {
         if (configApplyDepth > 0) configApplyDepth--;
         if (configApplyDepth == 0) {
            saveResolvedState = successful && autoSaveDeferredDuringApply;
            autoSaveDeferredDuringApply = false;
         }
      }
      if (saveResolvedState) autoSave();
   }
    @Exclude
   public void flushAutoSave() {
      boolean runOnCurrentThread = false;
      synchronized (autoSaveLock) {
         if (configApplyDepth > 0) {
            autoSaveDeferredDuringApply = true;
            return;
         }
         autoSaveRequested = true;
         if (!autoSaveWorkerRunning) {
            autoSaveWorkerRunning = true;
            runOnCurrentThread = true;
         }
      }

      if (runOnCurrentThread) {
         drainAutoSaveRequests();
         return;
      }

      boolean interrupted = false;
      synchronized (autoSaveLock) {
         while (autoSaveWorkerRunning) {
            try {
               autoSaveLock.wait();
            } catch (InterruptedException ignored) {
               interrupted = true;
            }
         }
      }
      if (interrupted) {
         Thread.currentThread().interrupt();
      }
   }

    @Exclude
   private void drainAutoSaveRequests() {
      while (true) {
         synchronized (autoSaveLock) {
            if (!autoSaveRequested) {
               autoSaveWorkerRunning = false;
               autoSaveLock.notifyAll();
               return;
            }
            autoSaveRequested = false;
         }

         try {
            this.saveConfig("default");
         } catch (Throwable ignored) {
         }
      }
   }
}
