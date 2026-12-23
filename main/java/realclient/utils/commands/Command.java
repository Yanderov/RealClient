package realclient.utils.commands;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

import java.util.List;

@Environment(EnvType.CLIENT)
public interface Command {
   String name();

   List<String> aliases();

   String usage();

   String description();

   /** Short English tutorial shown by ".<command> help". Override with per-subcommand lines. */
   default List<String> tutorial() {
      return List.of(description(), "Usage: " + usage());
   }

   void execute(CommandContext var1, String var2) throws CommandException;
}
