package realclient.utils.bind;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.text.Text;
import realclient.RealClient;
import realclient.module.api.Module;
import realclient.utils.chat.ClientChat;
import realclient.utils.commands.Command;
import realclient.utils.commands.CommandContext;
import realclient.utils.commands.CommandException;
import realclient.utils.render.utils.KeyUtil;

import java.util.List;
import java.util.Locale;

@Environment(EnvType.CLIENT)
public final class BindCommand implements Command {
   private static final BindCommand INSTANCE = new BindCommand();
   private static final List<String> ALIASES = List.of(".bind", ".b");

   private BindCommand() {
   }

   public static BindCommand getInstance() {
      return INSTANCE;
   }

   @Override
   public String name() {
      return "bind";
   }

   @Override
   public List<String> aliases() {
      return ALIASES;
   }

   @Override
   public String usage() {
      return ALIASES.get(0) + " <add/remove/list/clear> [module] [key]";
   }

   @Override
   public String description() {
      return "Manage module keybinds";
   }

   @Override
   public void execute(CommandContext context, String arguments) throws CommandException {
      if (RealClient.get == null || RealClient.get.manager == null) {
         throw new CommandException("Система модулей ещё не готова");
      }
      if (arguments == null || arguments.isBlank()) {
         context.sendInfo("Usage: " + usage());
         return;
      }

      String[] parts = arguments.split("\\s+");
      String sub = parts[0].toLowerCase(Locale.ROOT);

      switch (sub) {
         case "add":
            handleAdd(context, parts);
            break;
         case "remove":
         case "rem":
         case "del":
         case "delete":
            handleRemove(context, parts);
            break;
         case "list":
            handleList(context);
            break;
         case "clear":
            handleClear(context);
            break;
         default:
            throw new CommandException("Неизвестное действие. Доступно: add/remove/list/clear");
      }
   }

   private void handleAdd(CommandContext context, String[] parts) throws CommandException {
      if (parts.length < 3) {
         throw new CommandException("Использование: " + ALIASES.get(0) + " add <module> <key>");
      }
      String keyToken = parts[parts.length - 1];
      String moduleName = String.join(" ", java.util.Arrays.copyOfRange(parts, 1, parts.length - 1));

      Module module = findModule(moduleName);
      if (module == null) {
         throw new CommandException("Модуль '" + moduleName + "' не найден");
      }
      if (!module.supportsBinds()) {
         throw new CommandException("Модуль '" + module.name + "' не поддерживает бинды");
      }

      int key = resolveKey(keyToken);
      if (key == Integer.MIN_VALUE) {
         throw new CommandException("Неизвестная клавиша '" + keyToken + "'");
      }

      module.bind = key;
      if (RealClient.get.configManager != null) RealClient.get.configManager.autoSave();
      context.sendSuccess(Text.empty().append(ClientChat.muted("For ")).append(ClientChat.theme(module.name)).append(ClientChat.muted(" key bound: ")).append(ClientChat.theme(KeyUtil.getKey(key)))
              .append(ClientChat.actionGap()).append(ClientChat.suggestAction("remove", ".bind remove " + module.name,
                      ClientChat.ActionTone.DANGER, "Insert unbind command")));
   }

   private void handleRemove(CommandContext context, String[] parts) throws CommandException {
      if (parts.length < 2) {
         throw new CommandException("Использование: " + ALIASES.get(0) + " remove <module>");
      }
      String moduleName = String.join(" ", java.util.Arrays.copyOfRange(parts, 1, parts.length));
      Module module = findModule(moduleName);
      if (module == null) {
         throw new CommandException("Модуль '" + moduleName + "' не найден");
      }
      if (module.bind == -1) {
         throw new CommandException("У модуля '" + module.name + "' нет бинда");
      }
      module.bind = -1;
      if (RealClient.get.configManager != null) RealClient.get.configManager.autoSave();
      context.sendSuccess(Text.empty().append(ClientChat.muted("Bind removed from module ")).append(ClientChat.theme(module.name)));
   }

   private void handleList(CommandContext context) {
      List<Module> modules = RealClient.get.manager.getModules();
      long boundCount = modules.stream().filter(module -> module.bind != -1).count();
      if (boundCount == 0) {
         context.sendInfo("No binds set");
         return;
      }
      context.sendInfo(Text.empty()
              .append(ClientChat.muted("Binds set: "))
              .append(ClientChat.theme(String.valueOf(boundCount)))
              .append(ClientChat.actionGap()).append(ClientChat.suggestAction("clear", ".bind clear", ClientChat.ActionTone.DANGER,
                      "Insert clear all binds command")));
      for (int i = 0; i < modules.size(); i++) {
         Module module = modules.get(i);
         if (module.bind == -1) continue;
         context.sendEntry(ClientChat.Icon.BIND, Text.empty()
                 .append(ClientChat.theme(module.name))
                 .append(ClientChat.secondary("  •  "))
                 .append(ClientChat.muted("key "))
                 .append(ClientChat.theme(KeyUtil.getKey(module.bind)))
                 .append(ClientChat.secondary("  •  "))
                 .append(ClientChat.state("bound", true))
                 .append(ClientChat.actionGap())
                 .append(ClientChat.suggestAction("change", ".bind add " + module.name + " ", ClientChat.ActionTone.PRIMARY,
                         "Press a new key"))
                 .append(ClientChat.actionGap())
                 .append(ClientChat.suggestAction("remove", ".bind remove " + module.name, ClientChat.ActionTone.DANGER,
                         "Insert unbind command")));
      }
   }

   private void handleClear(CommandContext context) {
      int count = 0;
      for (Module module : RealClient.get.manager.getModules()) {
         if (module.bind != -1) {
            module.bind = -1;
            count++;
         }
      }
      if (RealClient.get.configManager != null) RealClient.get.configManager.autoSave();
      context.sendSuccess(Text.empty().append(ClientChat.muted("Binds cleared: ")).append(ClientChat.theme(String.valueOf(count))));
   }

   private static Module findModule(String name) {
      if (name == null || name.isBlank()) return null;
      String normalized = name.trim();
      List<Module> modules = RealClient.get.manager.getModules();

      for (Module module : modules) {
         if (module.name.equalsIgnoreCase(normalized)) return module;
      }

      String compact = normalized.replace(" ", "");
      for (Module module : modules) {
         if (module.name.replace(" ", "").equalsIgnoreCase(compact)) return module;
      }
      return null;
   }

   private static int resolveKey(String token) {
      if (token == null || token.isBlank()) return Integer.MIN_VALUE;
      String up = token.trim().toUpperCase(Locale.ROOT);
      if ("NONE".equals(up) || "NULL".equals(up)) return -1;
      Integer mapped = KeyUtil.keyMap.get(up);
      return mapped != null ? mapped : Integer.MIN_VALUE;
   }
}
