package realclient.utils.commands.suggestions;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import realclient.utils.commands.Command;
import realclient.utils.commands.CommandManager;
import realclient.utils.config.ConfigCommandSuggestions;
import realclient.utils.friends.FriendCommandSuggestions;
import realclient.utils.macro.MacroCommandSuggestions;
import realclient.utils.bind.BindCommandSuggestions;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Environment(EnvType.CLIENT)
public final class CommandSuggestionManager {
   private static final List<CommandSuggestionProvider> PROVIDERS = List.of(
      ConfigCommandSuggestions.getInstance(),
      FriendCommandSuggestions.getInstance(),
      MacroCommandSuggestions.getInstance(),
      BindCommandSuggestions.getInstance()
   );

   private CommandSuggestionManager() {
   }

   public static boolean supportsInput(String input) {
      if (".".equals(input)) {
         return true;
      } else {
         for (CommandSuggestionProvider provider : PROVIDERS) {
            if (provider.supportsInput(input) || provider.matchesAliasPrefix(input)) {
               return true;
            }
         }

         return findRegisteredCommand(input) != null || hasRegisteredAliasPrefix(input);
      }
   }

   public static CommandSuggestions.SuggestionSet collect(String input) {
      if (input == null) {
         return null;
      } else if (".".equals(input)) {
         return CommandSuggestions.of(collectAliasEntries(input));
      } else {
         for (CommandSuggestionProvider provider : PROVIDERS) {
            if (provider.supportsInput(input)) {
               CommandSuggestions.SuggestionSet set = provider.collect(input);
               if (set != null && !set.isEmpty()) {
                  return set;
               }
            }
         }

         CommandSuggestions.SuggestionSet genericArguments = collectRegisteredCommandArguments(input);
         if (genericArguments != null && !genericArguments.isEmpty()) {
            return genericArguments;
         }

         return input.startsWith(".") ? CommandSuggestions.of(collectAliasEntries(input)) : null;
      }
   }

   private static List<CommandSuggestions.SuggestionEntry> collectAliasEntries(String input) {
      List<CommandSuggestions.SuggestionEntry> entries = new ArrayList<>();

      String normalizedInput = input.toLowerCase(Locale.ROOT);
      for (CommandManager.RegisteredCommand registration : CommandManager.getInstance().getRegisteredCommands()) {
         Command command = registration.command();
         List<String> aliases = registration.aliases();
         AliasChoice choice = chooseAlias(aliases, normalizedInput);
         if (choice == null) {
            continue;
         }

         String completion = choice.alias().substring(Math.min(input.length(), choice.alias().length()));
         if (completion.isEmpty() && !".".equals(input)) {
            continue;
         }
         entries.add(new CommandSuggestions.SuggestionEntry(
            choice.alias(),
            usageTail(command.usage()),
            command.description(),
            groupLabel(command.name()),
            completion.isEmpty() ? null : completion,
            false
         ));
      }

      return entries.isEmpty() ? List.of() : List.copyOf(entries);
   }

   private static AliasChoice chooseAlias(List<String> aliases, String normalizedInput) {
      AliasChoice best = null;
      for (int index = 0; index < aliases.size(); index++) {
         String alias = aliases.get(index);
         if (!alias.startsWith(".") || !alias.toLowerCase(Locale.ROOT).startsWith(normalizedInput)) {
            continue;
         }

         AliasChoice candidate = new AliasChoice(alias, index == 0);
         if (best == null
            || candidate.primary() && !best.primary()
            || candidate.primary() == best.primary() && candidate.alias().length() < best.alias().length()) {
            best = candidate;
         }
      }
      return best;
   }

   private static String usageTail(String usage) {
      if (usage == null || usage.isBlank()) {
         return "";
      }

      String trimmed = usage.trim();
      int firstSpace = trimmed.indexOf(' ');
      if (firstSpace < 0 || firstSpace == trimmed.length() - 1) {
         return "";
      }

      return localizeSyntax(trimmed.substring(firstSpace + 1))
         .replace('<', '[')
         .replace('>', ']');
   }

   private static boolean hasRegisteredAliasPrefix(String input) {
      if (input == null || !input.startsWith(".")) {
         return false;
      }
      String normalizedInput = input.toLowerCase(Locale.ROOT);
      for (CommandManager.RegisteredCommand registration : CommandManager.getInstance().getRegisteredCommands()) {
         for (String alias : registration.aliases()) {
            if (alias.toLowerCase(Locale.ROOT).startsWith(normalizedInput)) {
               return true;
            }
         }
      }
      return false;
   }

   private static CommandSuggestions.SuggestionSet collectRegisteredCommandArguments(String input) {
      RegisteredAliasMatch match = findRegisteredCommand(input);
      if (match == null) {
         return null;
      }

      Command command = match.registration().command();
      List<GenericOption> options = presentOptions(command, parseOptions(command));
      if (options.isEmpty()) {
         return null;
      }

      String argsPortion = input.substring(match.aliasEnd());
      int leadingSpaces = countLeadingWhitespace(argsPortion);
      String rest = argsPortion.substring(leadingSpaces);
      boolean hasMoreThanSubCommand = false;
      String partialSubCommand = rest;
      int whitespace = firstWhitespace(rest);
      if (whitespace >= 0) {
         partialSubCommand = rest.substring(0, whitespace);
         hasMoreThanSubCommand = true;
      }

      if (hasMoreThanSubCommand) {
         GenericOption selected = findOption(options, partialSubCommand);
         if (selected == null || selected.syntax().isEmpty()) {
            return null;
         }
         return CommandSuggestions.of(List.of(new CommandSuggestions.SuggestionEntry(
            plainSyntax(selected.syntax()),
            "",
            selected.description(),
            "",
            null,
            false
         )));
      }

      String normalizedPartial = partialSubCommand.toLowerCase(Locale.ROOT);
      List<CommandSuggestions.SuggestionEntry> entries = new ArrayList<>();
      for (GenericOption option : options) {
         if (!normalizedPartial.isEmpty() && !option.name().toLowerCase(Locale.ROOT).startsWith(normalizedPartial)) {
            continue;
         }

         StringBuilder completion = new StringBuilder();
         if (argsPortion.isEmpty()) {
            completion.append(' ');
         }
         if (partialSubCommand.isEmpty()) {
            completion.append(option.name());
         } else if (option.name().length() >= partialSubCommand.length()) {
            completion.append(option.name().substring(partialSubCommand.length()));
         }
         if (!option.syntax().isEmpty()) {
            completion.append(' ');
         }

         entries.add(new CommandSuggestions.SuggestionEntry(
            option.name(),
            option.syntax(),
            option.description(),
            groupLabel(command.name()),
            normalizeCompletion(completion.toString()),
            false
         ));
      }
      return CommandSuggestions.of(entries);
   }

   private static RegisteredAliasMatch findRegisteredCommand(String input) {
      if (input == null || !input.startsWith(".")) {
         return null;
      }
      for (CommandManager.RegisteredCommand registration : CommandManager.getInstance().getRegisteredCommands()) {
         for (String alias : registration.aliases()) {
            if (input.length() < alias.length() || !input.regionMatches(true, 0, alias, 0, alias.length())) {
               continue;
            }
            if (input.length() == alias.length() || Character.isWhitespace(input.charAt(alias.length()))) {
               return new RegisteredAliasMatch(registration, alias.length());
            }
         }
      }
      return null;
   }

   private static List<GenericOption> parseOptions(Command command) {
      String tail = usageTail(command.usage());
      if (tail.isEmpty()) {
         return List.of();
      }

      String mainExpression = tail;
      String sharedSuffix = "";
      if (tail.charAt(0) == '[') {
         int closing = matchingBracket(tail, 0);
         if (closing > 0) {
            mainExpression = tail.substring(1, closing);
            sharedSuffix = tail.substring(closing + 1).trim();
         }
      }

      List<String> rawOptions = splitTopLevel(mainExpression);
      List<GenericOption> result = new ArrayList<>();
      for (String rawOption : rawOptions) {
         String full = rawOption.trim();
         if (!sharedSuffix.isEmpty()) {
            full = full + " " + sharedSuffix;
         }
         int split = firstWhitespace(full);
         String name = split < 0 ? full : full.substring(0, split);
         String syntax = split < 0 ? "" : full.substring(split).trim();
         if (!name.isEmpty()) {
            result.add(new GenericOption(name, syntax, ""));
         }
      }
      return result;
   }

   private static List<String> splitTopLevel(String expression) {
      List<String> result = new ArrayList<>();
      int depth = 0;
      int start = 0;
      for (int i = 0; i < expression.length(); i++) {
         char c = expression.charAt(i);
         if (c == '[') depth++;
         else if (c == ']') depth = Math.max(0, depth - 1);
         else if (depth == 0 && (c == '|' || c == '/')) {
            result.add(expression.substring(start, i));
            start = i + 1;
         }
      }
      result.add(expression.substring(start));
      return result;
   }

   private static int matchingBracket(String value, int opening) {
      int depth = 0;
      for (int i = opening; i < value.length(); i++) {
         char c = value.charAt(i);
         if (c == '[') depth++;
         else if (c == ']' && --depth == 0) return i;
      }
      return -1;
   }

   private static int firstWhitespace(String value) {
      for (int i = 0; i < value.length(); i++) {
         if (Character.isWhitespace(value.charAt(i))) return i;
      }
      return -1;
   }

   private static int countLeadingWhitespace(String value) {
      int index = 0;
      while (index < value.length() && Character.isWhitespace(value.charAt(index))) index++;
      return index;
   }

   private static GenericOption findOption(List<GenericOption> options, String name) {
      for (GenericOption option : options) {
         if (option.name().equalsIgnoreCase(name)) {
            return option;
         }
      }
      return null;
   }

   private static String plainSyntax(String syntax) {
      return syntax
         .replace("[", "")
         .replace("]", "")
         .replace("<", "")
         .replace(">", "")
         .trim();
   }

   private static String normalizeCompletion(String completion) {
      return completion == null || completion.isEmpty() ? null : completion;
   }

   private static String localizeSyntax(String syntax) {
      return syntax;
   }

   private static String groupLabel(String commandName) {
      return switch (commandName.toLowerCase(Locale.ROOT)) {
         case "config" -> "CONFIGS";
         case "friend" -> "FRIENDS";
         case "macro" -> "MACROS";
         case "bind" -> "BINDS";
         case "waypoint" -> "WAYPOINTS";
         case "event" -> "EVENTS";
         default -> commandName.toUpperCase(Locale.ROOT);
      };
   }

   private static List<GenericOption> presentOptions(Command command, List<GenericOption> parsed) {
      if (parsed.isEmpty()) {
         return parsed;
      }

      String commandName = command.name().toLowerCase(Locale.ROOT);
      List<GenericOption> result = new ArrayList<>(parsed.size());
      for (GenericOption option : parsed) {
         String name = option.name().toLowerCase(Locale.ROOT);
         result.add(new GenericOption(
            option.name(),
            optionSyntax(commandName, name, localizeSyntax(option.syntax())),
            optionDescription(commandName, name, command.description())
         ));
      }
      return List.copyOf(result);
   }

   private static String optionSyntax(String command, String option, String fallback) {
      return switch (command) {
         case "waypoint" -> switch (option) {
            case "add" -> "[name] [x y z]";
            case "remove" -> "[name]";
             case "delete", "event" -> "[name]";
            default -> "";
         };
         case "event" -> "remove".equals(option) ? "[name]" : "";
         default -> fallback;
      };
   }

   private static String optionDescription(String command, String option, String fallback) {
      return switch (command) {
         case "waypoint" -> switch (option) {
            case "add" -> "Create a new waypoint";
            case "remove" -> "Remove a waypoint";
            case "list" -> "Show all waypoints";
            case "clear" -> "Remove all waypoints";
             case "delete", "event" -> "Remove the event waypoint";
            default -> fallback;
         };
         case "event" -> switch (option) {
            case "remove" -> "Remove the selected event waypoint";
            case "clear" -> "Remove the current event waypoint";
            case "clearall" -> "Remove all event waypoints";
            case "list" -> "Show all event waypoints";
            default -> fallback;
         };
         default -> fallback;
      };
   }

   private record RegisteredAliasMatch(CommandManager.RegisteredCommand registration, int aliasEnd) {
   }

   private record AliasChoice(String alias, boolean primary) {
   }

   private record GenericOption(String name, String syntax, String description) {
   }
}
