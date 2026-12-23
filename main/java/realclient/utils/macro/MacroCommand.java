package realclient.utils.macro;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.text.Text;
import realclient.utils.chat.ClientChat;
import realclient.utils.commands.Command;
import realclient.utils.commands.CommandContext;
import realclient.utils.commands.CommandException;

@Environment(EnvType.CLIENT)
public final class MacroCommand implements Command {

   private static final MacroCommand INSTANCE = new MacroCommand();
   private static final List<String> ALIASES = List.of(".macro", ".m");

   private MacroCommand() {
   }

   public static MacroCommand getInstance() {
      return INSTANCE;
   }

   @Override
   public String name() {
      return "macro";
   }

   @Override
   public List<String> aliases() {
      return ALIASES;
   }

   @Override
   public String usage() {
      return ALIASES.get(0) + " <add/remove/list/clear> [key] [command]";
   }

   @Override
   public String description() {
      return "Manage command macros";
   }

   @Override
   public void execute(CommandContext context, String arguments) throws CommandException {
      if (arguments == null || arguments.isBlank()) {
         context.sendInfo("Usage: " + usage());
         return;
      }
      String[] parts = arguments.split("\\s+", 2);
      String sub = parts[0].toLowerCase(Locale.ROOT);
      String rest = parts.length > 1 ? parts[1].trim() : "";

      MacroManager mm = MacroManager.getInstance();
      switch (sub) {
         case "add": {
            String[] kv = rest.split("\\s+", 2);
            if (kv.length < 2 || kv[0].isBlank() || kv[1].isBlank()) {
               throw new CommandException("Использование: " + ALIASES.get(0) + " add <key> <command>");
            }
            String key = kv[0];
            String command = kv[1];
            if (mm.add(key, command)) {
               context.sendSuccess(Text.empty().append(ClientChat.muted("Macro bound: ")).append(ClientChat.theme(key.toUpperCase(Locale.ROOT))).append(ClientChat.secondary(" → ")).append(ClientChat.theme(command))
                       .append(ClientChat.actionGap()).append(ClientChat.suggestAction("delete", ".macro remove " + key,
                               ClientChat.ActionTone.DANGER, "Insert remove macro command")));
            } else {
               throw new CommandException("Неизвестная клавиша '" + key + "'. Используйте букву, цифру или SPACE/ENTER/TAB");
            }
            break;
         }
         case "remove":
         case "rem":
         case "del":
         case "delete": {
            if (rest.isBlank()) {
               throw new CommandException("Использование: " + ALIASES.get(0) + " remove <key>");
            }
            if (mm.remove(rest)) {
               context.sendSuccess(Text.empty().append(ClientChat.muted("Macro removed from key ")).append(ClientChat.theme(rest.toUpperCase(Locale.ROOT))));
            } else {
               throw new CommandException("На клавишу '" + rest + "' макрос не назначен");
            }
            break;
         }
         case "list": {
            Map<Integer, String> macros = mm.getMacros();
            if (macros.isEmpty()) {
               context.sendInfo("No macros set");
            } else {
               context.sendInfo(Text.empty().append(ClientChat.muted("Macros set: ")).append(ClientChat.theme(String.valueOf(macros.size())))
                       .append(ClientChat.actionGap()).append(ClientChat.suggestAction("clear", ".macro clear", ClientChat.ActionTone.DANGER,
                               "Insert remove all macros command")));
               for (Map.Entry<Integer, String> e : macros.entrySet()) {
                  context.sendEntry(ClientChat.Icon.MACRO, Text.empty()
                          .append(ClientChat.theme(MacroManager.keyName(e.getKey())))
                          .append(ClientChat.secondary("  →  "))
                          .append(ClientChat.muted(e.getValue()))
                          .append(ClientChat.secondary("  •  "))
                          .append(ClientChat.state("active", true))
                          .append(ClientChat.actionGap())
                          .append(ClientChat.suggestAction("change", ".macro add " + MacroManager.keyName(e.getKey()) + " " + e.getValue(),
                                  ClientChat.ActionTone.PRIMARY, "Edit macro command"))
                          .append(ClientChat.actionGap())
                          .append(ClientChat.suggestAction("delete", ".macro remove " + MacroManager.keyName(e.getKey()),
                                  ClientChat.ActionTone.DANGER, "Insert remove macro command")));
               }
            }
            break;
         }
         case "clear": {
            mm.clear();
            context.sendSuccess("All macros removed");
            break;
         }
         default:
            throw new CommandException("Неизвестное действие. Доступно: add/remove/list/clear");
      }
   }
}
