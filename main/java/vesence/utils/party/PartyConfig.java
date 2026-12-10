package vesence.utils.party;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import vesence.Vesence;

import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;

@Environment(EnvType.CLIENT)
public final class PartyConfig {

   private static final String DEFAULT_URL = "ws://92.63.189.69:443";
   private static final String DEFAULT_SECRET = "iWhjWLzdcAFV0UzEcTbmX7GC";

   private static final java.util.List<String> DEFAULT_ENDPOINTS = java.util.List.of(
         "ws://92.63.189.69:443",
         "ws://92.63.189.69:10870"
   );

   private static final String[] LEGACY_URLS = {":8765"};
   private static final String LEGACY_SECRET = "vesence-default";

   private String url = DEFAULT_URL;
   private String secret = DEFAULT_SECRET;
   private boolean enabled = true;
   private boolean loaded = false;

   private final java.util.List<String> savedCodes = new java.util.ArrayList<>();
   private static final int MAX_SAVED = 30;

   public synchronized String getUrl() {
      ensureLoaded();
      return url;
   }

   public synchronized java.util.List<String> getEndpoints() {
      ensureLoaded();
      java.util.LinkedHashSet<String> set = new java.util.LinkedHashSet<>();
      if (url != null && !url.isBlank()) set.add(url.trim());
      set.addAll(DEFAULT_ENDPOINTS);
      return new java.util.ArrayList<>(set);
   }

   public synchronized String getSecret() {
      ensureLoaded();
      return secret;
   }

   public synchronized boolean isEnabled() {
      ensureLoaded();
      return enabled;
   }

   public synchronized void setUrl(String url) {
      if (url != null && !url.isBlank()) {
         this.url = url.trim();
         save();
      }
   }

   public synchronized void setSecret(String secret) {
      if (secret != null && !secret.isBlank()) {
         this.secret = secret.trim();
         save();
      }
   }

   public synchronized void setEnabled(boolean enabled) {
      this.enabled = enabled;
      save();
   }

   public synchronized void addCode(String code) {
      if (code == null || code.isBlank()) return;
      ensureLoaded();
      String c = code.trim().toUpperCase(java.util.Locale.ROOT);
      savedCodes.remove(c);
      savedCodes.add(0, c);
      while (savedCodes.size() > MAX_SAVED) savedCodes.remove(savedCodes.size() - 1);
      save();
   }

   public synchronized void removeCode(String code) {
      if (code == null) return;
      ensureLoaded();
      if (savedCodes.remove(code.trim().toUpperCase(java.util.Locale.ROOT))) save();
   }

   public synchronized void clearCodes() {
      ensureLoaded();
      savedCodes.clear();
      save();
   }

   public synchronized java.util.List<String> getCodes() {
      ensureLoaded();
      return new java.util.ArrayList<>(savedCodes);
   }

   private File getFile() {
      File root = Vesence.get != null ? Vesence.get.root : new File("RealClient");
      return new File(root, "party.json");
   }

   private void ensureLoaded() {
      if (!loaded) {
         load();
      }
   }

   public synchronized void load() {
      loaded = true;
      File file = getFile();
      if (!file.exists()) {
         save();
         return;
      }
      try (FileReader reader = new FileReader(file)) {
         JsonObject obj = JsonParser.parseReader(reader).getAsJsonObject();
         if (obj.has("url")) url = obj.get("url").getAsString();
         if (obj.has("secret")) secret = obj.get("secret").getAsString();
         if (obj.has("enabled")) enabled = obj.get("enabled").getAsBoolean();
         if (obj.has("codes") && obj.get("codes").isJsonArray()) {
            savedCodes.clear();
            for (com.google.gson.JsonElement el : obj.getAsJsonArray("codes")) {
               try {
                  String c = el.getAsString();
                  if (c != null && !c.isBlank() && !savedCodes.contains(c)) savedCodes.add(c);
               } catch (Exception ignored) {
               }
            }
         }
      } catch (Exception e) {
         System.err.println("[Party] Failed to load config: " + e.getMessage());
      }

      boolean migrated = false;
      if (url == null || url.isBlank()) {
         url = DEFAULT_URL;
         migrated = true;
      } else {
         for (String legacy : LEGACY_URLS) {
            if (url.contains(legacy)) {
               url = DEFAULT_URL;
               migrated = true;
               break;
            }
         }
      }
      if (secret == null || secret.isBlank() || secret.equals(LEGACY_SECRET)) {
         secret = DEFAULT_SECRET;
         migrated = true;
      }
      if (migrated) {
         System.out.println("[Party] Config migrated to " + url);
         save();
      }
   }

   public synchronized void save() {
      File file = getFile();
      try {
         if (file.getParentFile() != null) file.getParentFile().mkdirs();
      } catch (Exception ignored) {
      }
      JsonObject obj = new JsonObject();
      obj.addProperty("url", url);
      obj.addProperty("secret", secret);
      obj.addProperty("enabled", enabled);
      com.google.gson.JsonArray codesArr = new com.google.gson.JsonArray();
      for (String c : savedCodes) codesArr.add(c);
      obj.add("codes", codesArr);
      try (FileWriter writer = new FileWriter(file)) {
         new GsonBuilder().setPrettyPrinting().create().toJson(obj, writer);
      } catch (Exception e) {
         System.err.println("[Party] Failed to save config: " + e.getMessage());
      }
   }
}
