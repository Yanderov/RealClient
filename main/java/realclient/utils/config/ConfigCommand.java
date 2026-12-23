package realclient.utils.config;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import realclient.RealClient;
import realclient.module.impl.visuals.Hud;
import realclient.utils.cfg.Config;
import realclient.utils.cfg.ConfigManager;
import realclient.utils.commands.Command;
import realclient.utils.commands.CommandContext;
import realclient.utils.commands.CommandException;
import realclient.utils.chat.ClientChat;
import realclient.utils.notifications.NotificationPreset;
import realclient.utils.notifications.Notifications;

import java.util.*;
import java.util.stream.Collectors;

@Environment(EnvType.CLIENT)
public final class ConfigCommand implements Command {
   private static final ConfigCommand INSTANCE = new ConfigCommand();
   private static final List<String> COMMAND_ALIASES = List.of(".cfg", ".c", ".config", ".cgf", ".fig");
   private static final Map<String, CommandMetadata> COMMAND_DEFINITIONS;
   private static final List<String> SUB_COMMANDS;
   private static final String SUPPORTED_COMMANDS = "save/load/list/delete";

   private ConfigCommand() {
   }

   public static ConfigCommand getInstance() {
      return INSTANCE;
   }

   public List<String> getCommandAliases() {
      return COMMAND_ALIASES;
   }

   public List<String> getSubCommands() {
      return SUB_COMMANDS;
   }

   public Map<String, CommandMetadata> getCommandMetadata() {
      return COMMAND_DEFINITIONS;
   }

   @Override
   public String name() {
      return "config";
   }

   @Override
   public List<String> aliases() {
      return COMMAND_ALIASES;
   }

   @Override
   public String usage() {
      return COMMAND_ALIASES.get(0) + " <save/load/list/delete>";
   }

   @Override
   public String description() {
      return "Manage client config profiles";
   }

   @Override
   public void execute(CommandContext context, String arguments) throws CommandException {
      if (RealClient.get.configManager == null) {
         throw new CommandException("Система конфигураций ещё не готова");
      } else if (arguments != null && !arguments.isBlank()) {
         String[] parts = arguments.split("\\s+", 2);
         String subCommand = parts[0].toLowerCase(Locale.ROOT);
         String remainder = parts.length > 1 ? parts[1].trim() : "";
         switch (subCommand) {
            case "save":
               this.handleSave(context, remainder);
               break;
            case "load":
               this.handleLoad(context, remainder);
               break;
            case "list":
               this.handleList(context);
               break;
            case "delete":
               this.handleDelete(context, remainder);
               break;
            case "dir":
            case "folder":
            case "open":
               this.handleDir(context);
               break;
            case "reset":
               this.handleReset(context);
               break;
            default:
               throw new CommandException("Неизвестное действие. Доступно: save/load/list/delete/dir/reset");
         }
      } else {
         context.sendInfo(
            "Usage: "
               + COMMAND_DEFINITIONS.values().stream().map(metadata -> COMMAND_ALIASES.get(0) + " " + metadata.usage()).collect(Collectors.joining(", "))
         );
      }
   }

   private void handleSave(CommandContext context, String name) throws CommandException {
      if (name != null && !name.isBlank()) {
         ConfigManager configManager = RealClient.get.configManager;
         if (configManager.saveConfig(name)) {
            context.sendSuccess(Text.empty().append(ClientChat.muted("Config ")).append(ClientChat.theme(name)).append(ClientChat.muted(" saved"))
                    .append(ClientChat.actionGap()).append(ClientChat.suggestAction("load", ".cfg load " + name,
                            ClientChat.ActionTone.PRIMARY, "Insert load command"))
                    .append(ClientChat.actionGap()).append(ClientChat.suggestAction("delete", ".cfg delete " + name,
                            ClientChat.ActionTone.DANGER, "Insert delete command")));
            Notifications.show(NotificationPreset.CONFIG_SAVED, name);
         } else {
            throw new CommandException("Не удалось сохранить конфигурацию '" + name + "'");
         }
      } else {
         throw new CommandException("Укажите название конфигурации");
      }
   }

   private void handleLoad(CommandContext context, String name) throws CommandException {
      if (name != null && !name.isBlank()) {
         ConfigManager configManager = RealClient.get.configManager;
         if (configManager.loadConfig(name)) {
            context.sendSuccess(Text.empty().append(ClientChat.muted("Config ")).append(ClientChat.theme(name)).append(ClientChat.muted(" loaded"))
                    .append(ClientChat.actionGap()).append(ClientChat.suggestAction("save", ".cfg save " + name,
                            ClientChat.ActionTone.NEUTRAL, "Insert save command")));
            Notifications.show(NotificationPreset.CONFIG_LOADED, name);
         } else {
            throw new CommandException("Конфигурация '" + name + "' не найдена или не загрузилась");
         }
      } else {
         throw new CommandException("Укажите название конфигурации для загрузки");
      }
   }

   private void handleList(CommandContext context) {
      ConfigManager configManager = RealClient.get.configManager;
      List<Config> configs = configManager.getContents();
      if (configs.isEmpty()) {
         context.sendInfo("No saved configs");
      } else {
         context.sendInfo(Text.empty().append(ClientChat.muted("Saved configs: ")).append(ClientChat.theme(String.valueOf(configs.size())))
                 .append(ClientChat.actionGap()).append(ClientChat.suggestAction("folder", ".cfg dir", ClientChat.ActionTone.NEUTRAL,
                         "Open configs folder")));
         for (Config config : configs) {
            context.sendEntry(ClientChat.Icon.CONFIG, Text.empty()
                    .append(ClientChat.theme(config.getName()))
                    .append(ClientChat.secondary("  •  "))
                    .append(ClientChat.state("available", true))
                    .append(ClientChat.actionGap())
                    .append(ClientChat.suggestAction("load", ".cfg load " + config.getName(), ClientChat.ActionTone.PRIMARY,
                            "Insert load command"))
                    .append(ClientChat.actionGap())
                    .append(ClientChat.suggestAction("delete", ".cfg delete " + config.getName(), ClientChat.ActionTone.DANGER,
                            "Insert delete command")));
         }
      }
   }

   private void handleDelete(CommandContext context, String name) throws CommandException {
      if (name != null && !name.isBlank()) {
         ConfigManager configManager = RealClient.get.configManager;
         if (configManager.deleteConfig(name)) {
            context.sendSuccess(Text.empty().append(ClientChat.muted("Config ")).append(ClientChat.theme(name)).append(ClientChat.muted(" removed")));
            Notifications.show(NotificationPreset.CONFIG_DELETED, name);
         } else {
            throw new CommandException("Конфигурация '" + name + "' не найдена или не удалилась");
         }
      } else {
         throw new CommandException("Укажите название конфигурации для удаления");
      }
   }

   private void handleDir(CommandContext context) throws CommandException {
      java.io.File dir = ConfigManager.configDirectory;
      try {
         if (!dir.exists()) {
            dir.mkdirs();
         }
         boolean opened = false;
         if (java.awt.Desktop.isDesktopSupported()) {
            java.awt.Desktop desktop = java.awt.Desktop.getDesktop();
            if (desktop.isSupported(java.awt.Desktop.Action.OPEN)) {
               desktop.open(dir);
               opened = true;
            }
         }
         if (!opened) {

            String os = System.getProperty("os.name").toLowerCase(Locale.ROOT);
            if (os.contains("win")) {
               new ProcessBuilder("explorer.exe", dir.getAbsolutePath()).start();
               opened = true;
            }
         }
         if (opened) {
            context.sendSuccess("Configs folder opened");
         } else {
            context.sendInfo(this.directoryMessage(dir));
         }
      } catch (Exception e) {
         context.sendInfo(this.directoryMessage(dir));
      }
   }

   private Text directoryMessage(java.io.File dir) {
      return Text.empty()
              .append(ClientChat.muted("Configs folder: "))
              .append(ClientChat.theme(dir.getAbsolutePath()))
              .append(ClientChat.actionGap())
              .append(ClientChat.openFileAction("open", dir, ClientChat.ActionTone.PRIMARY,
                      "Открыть папку конфигураций"))
              .append(ClientChat.actionGap())
              .append(ClientChat.copyAction("copy", dir.getAbsolutePath(), ClientChat.ActionTone.NEUTRAL,
                      "Copy folder path"));
   }

   private void handleReset(CommandContext context) {
      int disabled = 0;
      for (realclient.module.api.Module module : RealClient.get.manager.module) {
         try {
            if (module.enable) {
               module.toggle();
               disabled++;
            }
            resetModuleSettings(module);

            module.bind = -1;
            resetBindSettings(module);
         } catch (Exception ignored) {
         }
      }

      try {
         realclient.utils.cfg.DraggableManager.getInstance().resetHudElements();
      } catch (Exception ignored) {
      }
      if (RealClient.get.configManager != null) {
         RealClient.get.configManager.autoSave();
      }
      context.sendSuccess(Text.empty()
              .append(ClientChat.muted("Reset done: modules disabled — "))
              .append(ClientChat.theme(String.valueOf(disabled)))
              .append(ClientChat.muted(", settings and HUD restored")));
      Notifications.show(NotificationPreset.CONFIG_RESET, "Modules disabled: " + disabled);
   }

   private void resetModuleSettings(realclient.module.api.Module module) {
      for (realclient.module.api.setting.Setting<?> set : module.getSettings()) {
         if (set instanceof realclient.module.api.setting.impl.BooleanSetting bs) {
            bs.set(bs.getDefault());
         } else if (set instanceof realclient.module.api.setting.impl.SliderSetting ss) {
            ss.current = ss.getDefault();
         } else if (set instanceof realclient.module.api.setting.impl.ModeSetting ms) {
            ms.currentMode = ms.getDefault();
         } else if (set instanceof realclient.module.api.setting.impl.MultiBooleanSetting mbs) {
            for (realclient.module.api.setting.impl.BooleanSetting b : mbs.settings) {
               b.set(b.getDefault());
            }
         }
      }
   }

   private void resetBindSettings(realclient.module.api.Module module) {
      for (realclient.module.api.setting.Setting<?> set : module.getSettings()) {
         if (set instanceof realclient.module.api.setting.impl.BindSettings bs) {
            bs.key = -1;
            bs.active = false;
         }
      }
   }

   static {
      Map<String, CommandMetadata> commands = new LinkedHashMap<>();
      commands.put("save", new CommandMetadata("save <name>", ArgumentType.NEW_CONFIG_NAME, "Сохранить текущую конфигурацию"));
      commands.put(
         "load", new CommandMetadata("load <name>", ArgumentType.EXISTING_CONFIG_NAME, "Загрузить конфигурацию и применить её настройки")
      );
      commands.put("list", new CommandMetadata("list", ArgumentType.NONE, "Показать все сохранённые конфигурации"));
      commands.put("delete", new CommandMetadata("delete <name>", ArgumentType.EXISTING_CONFIG_NAME, "Удалить сохранённую конфигурацию"));
      commands.put("dir", new CommandMetadata("dir", ArgumentType.NONE, "Открыть папку конфигураций"));
      commands.put("reset", new CommandMetadata("reset", ArgumentType.NONE, "Отключить модули и сбросить настройки и HUD"));
      COMMAND_DEFINITIONS = Collections.unmodifiableMap(commands);
      SUB_COMMANDS = List.copyOf(COMMAND_DEFINITIONS.keySet());
   }

   @Environment(EnvType.CLIENT)
   public static enum ArgumentType {
      NONE,
      NEW_CONFIG_NAME,
      EXISTING_CONFIG_NAME;
   }

   @Environment(EnvType.CLIENT)
   public record CommandMetadata(String usage, ArgumentType argumentType, String description) {
   }
}
