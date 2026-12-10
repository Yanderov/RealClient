package vesence.utils.cfg;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import vesence.Vesence;
import vesence.module.api.Module;
import vesence.module.impl.visuals.Hud;
import vesence.module.impl.visuals.HudToggleModule;
import vesence.renderengine.utils.animation.Animation;
import vesence.renderengine.utils.animation.impl.EaseInOutQuad;

import java.io.File;
import java.util.HashMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;

@Environment(EnvType.CLIENT)
public final class Config implements ConfigUpdater {
   private final String name;
   private final File file;
   public Animation animation1 = new EaseInOutQuad(500, 1.0);
   public Animation animation2 = new EaseInOutQuad(300, 1.0);
   public Animation animation3 = new EaseInOutQuad(300, 1.0);
   public Animation animation4 = new EaseInOutQuad(300, 1.0);
   public Animation animation5 = new EaseInOutQuad(500, 1.0);

   public Config(String name) {
      this(name, true);
   }

   Config(String name, boolean materializeFile) {
      this.name = name;
      this.file = new File(ConfigManager.configDirectory, name + ".json");
      if (materializeFile && !this.file.exists()) {
         try {
            this.file.createNewFile();
         } catch (Exception var3) {
         }
      }
   }

   public File getFile() {
      return this.file;
   }

   public String getName() {
      return this.name;
   }

   @Override
   public JsonObject save() {
      JsonObject jsonObject = saveGlobalState();
      JsonObject modulesObject = new JsonObject();

      for (Module module : Vesence.get.manager.module) {
         modulesObject.add(module.name, module.save());
      }

      jsonObject.add("Features", modulesObject);
      return jsonObject;
   }

   /** Everything except the module states: used when a bot is on screen and only the UI must be saved. */
   public JsonObject saveGlobalState() {
      JsonObject jsonObject = new JsonObject();
      JsonObject draggablePositions = new JsonObject();
      Map<String, JsonObject> elementStates = DraggableManager.getInstance().snapshotElementStates();

      for (Entry<String, JsonObject> entry : elementStates.entrySet()) {
         draggablePositions.add(entry.getKey(), entry.getValue());
      }

      jsonObject.add("DraggablePositions", draggablePositions);
      jsonObject.add("InterfacePositions", vesence.wui.api.storages.implement.DragStorage.snapshot());
      JsonObject compactNavigation = new JsonObject();
      JsonArray mainOrder = new JsonArray();
      for (String id : vesence.ui.clickgui.compact.CompactGuiScreen.getMainCategoryOrderIds()) {
         mainOrder.add(id);
      }
      JsonArray utilityOrder = new JsonArray();
      for (String id : vesence.ui.clickgui.compact.CompactGuiScreen.getUtilityTabOrderIds()) {
         utilityOrder.add(id);
      }
      compactNavigation.add("MainOrder", mainOrder);
      compactNavigation.add("UtilityOrder", utilityOrder);
      jsonObject.add("CompactNavigation", compactNavigation);
      return jsonObject;
   }

   @Override
   public void load(JsonObject object) {
      System.out.println("[Config] Loading config: " + this.name);
      if (object.has("Features")) {
         JsonObject modulesObject = object.getAsJsonObject("Features");
         migrateAutoTotemHealth(modulesObject);
         migrateRenamedModule(modulesObject, "Hud", "Interface");
         migrateRenamedModule(modulesObject, "Ивенты", "Events");
         migrateRenamedHudElement(modulesObject, "Ивенты", "Events");
         migrateRenamedModule(modulesObject, "Tags", "NameTag");
         migrateRenamedModule(modulesObject, "NEW Attackaura", "Aura");
         migrateRenamedModule(modulesObject, "NEW Aimassist", "Aimassist");
         migrateRenamedModule(modulesObject, "NEW ElytraTarget", "ElytraTarget");
         migrateRenamedModule(modulesObject, "NEW Free Cam", "Free Cam");
         migrateRenamedModule(modulesObject, "NEW Triggerbot", "Triggerbot");
         migrateRenamedModule(modulesObject, "Click Action", "ClickHelper");
         migrateRenamedModule(modulesObject, "Click Action Delta", "ClickHelper");
         migrateRenamedModule(modulesObject, "Delta - No Delay", "NoDelay");
          // NoJumpDelay was merged into NoDelay (its "Прыжки" toggle): carry the enable over, then drop the old key.
          if (modulesObject.has("NoJumpDelay") && modulesObject.get("NoJumpDelay").isJsonObject()) {
             JsonObject oldJump = modulesObject.getAsJsonObject("NoJumpDelay");
             boolean wasEnabled = oldJump.has("enable") && oldJump.get("enable").getAsBoolean();
             if (wasEnabled) {
                if (!modulesObject.has("NoDelay")) {
                   modulesObject.add("NoDelay", oldJump.deepCopy());
                } else if (modulesObject.get("NoDelay").isJsonObject()) {
                   JsonObject noDelay = modulesObject.getAsJsonObject("NoDelay");
                   if (!noDelay.has("enable") || !noDelay.get("enable").getAsBoolean()) {
                      noDelay.addProperty("enable", true);
                   }
                }
             }
             modulesObject.remove("NoJumpDelay");
          }
         dropRemovedModule(modulesObject, "TriplePotionSwap");
         dropRemovedModule(modulesObject, "Delta - Potion Thrower");
         migrateRenamedModule(modulesObject, "Delta - Server Assistant", "FtHelper");
         migrateRenamedModule(modulesObject, "Delta - Screen Walk", "GuiMove");
         migrateRenamedModule(modulesObject, "Delta - Sprint", "Sprint");
         migrateRenamedModule(modulesObject, "Delta - Use Tracker", "UseTracker");
         dropRemovedModule(modulesObject, "Board Spoofer");
         dropRemovedModule(modulesObject, "Delta - Board Spoofer");
         dropRemovedModule(modulesObject, "AutoReg");
          dropRemovedModule(modulesObject, "AutoJoin");
          dropRemovedModule(modulesObject, "ElytraFlight");
          dropRemovedModule(modulesObject, "ScoreboardHealth");
          dropRemovedModule(modulesObject, "AutoCommand");
          dropRemovedModule(modulesObject, "SphereHelper");
          dropRemovedModule(modulesObject, "AutoPotion");
         migrateRenamedModule(modulesObject, "Delta - Crosshair", "Crosshair Port");
         migrateRenamedModule(modulesObject, "Delta - No Crouch", "No Crouch");
         migrateRenamedModule(modulesObject, "Delta - Sound Reducer", "Sound Reducer");
         migrateRenamedModule(modulesObject, "Delta - Structures", "Structures");
         migrateRenamedModule(modulesObject, "Delta - Wind Hop", "Wind Hop");
         migrateRenamedModule(modulesObject, "Delta Server Binds", "Server Binds");
         migrateRenamedHudElement(modulesObject, "Delta Server Binds", "Server Binds");
         int enabledCount = 0;

         for (Module module : Vesence.get.manager.module) {
            if (module.enable) {
               module.setState(false);
            }

            if (modulesObject.has(module.name)) {
               module.load(modulesObject.getAsJsonObject(module.name));
               if (module.enable) {
                  enabledCount++;
                  System.out.println("[Config] Module enabled: " + module.name);
               }
            } else if (module.defaultEnabled) {
               module.setState(true);
               enabledCount++;
               System.out.println("[Config] Module enabled by default: " + module.name);
            }
         }

         for (Module module : Vesence.get.manager.module) {
            if (module.hiddenFromGui && module.defaultEnabled && !module.enable) module.setState(true);
         }

         vesence.module.impl.misc.BetterMinecraft betterMinecraft =
                 Vesence.get.manager.get(vesence.module.impl.misc.BetterMinecraft.class);
         if (betterMinecraft != null) {
            betterMinecraft.synchronizeMovedModules();
         }

         vesence.module.impl.visuals.Ambience customWorld =
                 Vesence.get.manager.get(vesence.module.impl.visuals.Ambience.class);
         if (customWorld != null) {
            customWorld.synchronizeFlyingBeetle();
         }

         syncHudModules(modulesObject);
         System.out.println("[Config] Total modules enabled: " + enabledCount);
      }

      if (object.has("DraggablePositions")) {
         JsonObject draggablePositions = object.getAsJsonObject("DraggablePositions");
         migrateRenamedModule(draggablePositions, "Delta Server Binds", "Server Binds");
         Map<String, JsonObject> elementStates = new HashMap<>();

         for (String key : draggablePositions.keySet()) {
            JsonObject posObject = draggablePositions.getAsJsonObject(key);
            elementStates.put(key, posObject);
         }

         DraggableManager.getInstance().loadElementStates(elementStates);
         System.out.println("[Config] Loaded " + elementStates.size() + " element states");
      }

      if (object.has("InterfacePositions") && object.get("InterfacePositions").isJsonObject()) {
         vesence.wui.api.storages.implement.DragStorage.applyConfig(object.getAsJsonObject("InterfacePositions"));
      }

      if (object.has("CompactNavigation") && object.get("CompactNavigation").isJsonObject()) {
         JsonObject compactNavigation = object.getAsJsonObject("CompactNavigation");
         List<String> mainOrder = readStringArray(compactNavigation, "MainOrder");
         List<String> utilityOrder = readStringArray(compactNavigation, "UtilityOrder");
         vesence.ui.clickgui.compact.CompactGuiScreen.loadNavigationOrder(mainOrder, utilityOrder);
      }
   }

   /** Bring the previous port's accidental health defaults back to Phobia's original thresholds. */
   private static void migrateAutoTotemHealth(JsonObject modules) {
      if (!modules.has("AutoTotem") || !modules.get("AutoTotem").isJsonObject()) return;
      JsonObject module = modules.getAsJsonObject("AutoTotem");
      if (!module.has("Settings") || !module.get("Settings").isJsonObject()) return;
      JsonObject settings = module.getAsJsonObject("Settings");
      if (settings.has("Здоровье") && settings.get("Здоровье").isJsonPrimitive()
              && settings.get("Здоровье").getAsDouble() == 4.0) {
         settings.addProperty("Здоровье", 16.0);
      }
      if (settings.has("Здоровье на элитре") && settings.get("Здоровье на элитре").isJsonPrimitive()
              && settings.get("Здоровье на элитре").getAsDouble() == 4.0) {
         settings.addProperty("Здоровье на элитре", 10.0);
      }
   }

   private static void migrateRenamedModule(JsonObject modules, String oldName, String newName) {
      if (!modules.has(newName) && modules.has(oldName)) {
         modules.add(newName, modules.get(oldName).deepCopy());
      }
   }

   /** Removed features must not keep their settings in saved configs. */
   private static void dropRemovedModule(JsonObject modules, String name) {
      modules.remove(name);
   }

   private static void migrateRenamedHudElement(JsonObject modules, String oldName, String newName) {
      String hudKey = modules.has("Interface") ? "Interface" : "Hud";
      if (!modules.has(hudKey) || !modules.get(hudKey).isJsonObject()) return;
      JsonObject hud = modules.getAsJsonObject(hudKey);
      if (!hud.has("Settings") || !hud.get("Settings").isJsonObject()) return;
      JsonObject settings = hud.getAsJsonObject("Settings");
      for (String key : new ArrayList<>(settings.keySet())) {
         JsonElement value = settings.get(key);
         if (value == null || !value.isJsonObject()) continue;
         JsonObject options = value.getAsJsonObject();
         if (!options.has(newName) && options.has(oldName)) {
            options.add(newName, options.get(oldName).deepCopy());
         }
      }
   }

   private static List<String> readStringArray(JsonObject object, String key) {
      List<String> values = new ArrayList<>();
      if (!object.has(key) || !object.get(key).isJsonArray()) return values;
      for (JsonElement element : object.getAsJsonArray(key)) {
         if (element.isJsonPrimitive() && element.getAsJsonPrimitive().isString()) {
            values.add(element.getAsString());
         }
      }
      return values;
   }

   private static void syncHudModules(JsonObject modulesObject) {
      Hud hud = Vesence.get.manager.get(Hud.class);
      if (hud == null) return;

      // The element list stored with "Interface" is what the player really had on screen. The per-element
      // toggle modules could be stale (elements switched in Interface itself) and overwrote it on every load.
      JsonObject savedElements = null;
      if (modulesObject.has("Interface") && modulesObject.get("Interface").isJsonObject()) {
         JsonObject settings = modulesObject.getAsJsonObject("Interface").getAsJsonObject("Settings");
         if (settings != null && settings.has("Элементы") && settings.get("Элементы").isJsonObject()) {
            savedElements = settings.getAsJsonObject("Элементы");
         }
      }

      boolean anyEnabled = false;
      for (Module module : Vesence.get.manager.module) {
         if (!(module instanceof HudToggleModule toggle)) continue;

         if (savedElements != null && savedElements.has(toggle.elementName())) {
            hud.setElementEnabled(toggle.elementName(), savedElements.get(toggle.elementName()).getAsBoolean());
            toggle.syncFromHud();
         } else {
            if (!modulesObject.has(module.name)) {
               toggle.syncFromHud();
            }
            toggle.syncToHud();
         }
         anyEnabled |= toggle.enable;
      }

      if (hud.enable != anyEnabled) {
         hud.setState(anyEnabled);
      }
   }

}
