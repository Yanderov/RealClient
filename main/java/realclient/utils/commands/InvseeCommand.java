package realclient.utils.commands;

import java.util.List;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import realclient.module.impl.misc.InvseeExploit;

/** Команда .invsee &lt;ник&gt; (Silent InvseeCommand): запросить инвентарь у второго Minecraft-отправителя. */
@Environment(EnvType.CLIENT)
public final class InvseeCommand implements Command {
   private static final InvseeCommand INSTANCE = new InvseeCommand();
   private static final List<String> ALIASES = List.of(".invsee");

   private InvseeCommand() {
   }

   public static InvseeCommand getInstance() {
      return INSTANCE;
   }

   @Override
   public String name() {
      return "Invsee";
   }

   @Override
   public List<String> aliases() {
      return ALIASES;
   }

   @Override
   public String usage() {
      return ".invsee <nick>";
   }

   @Override
   public String description() {
      return "Request a player's inventory via a second client";
   }

   @Override
   public void execute(CommandContext ctx, String args) throws CommandException {
      String nick = args == null ? "" : args.trim();
      if (nick.isEmpty()) {
         ctx.sendInfo("Usage: " + usage());
         return;
      }
      InvseeExploit module = InvseeExploit.getInstance();
      if (module == null) {
         ctx.sendError("Invsee Exploit module is not available");
         return;
      }
      module.request(nick.split("\s+")[0]);
   }
}
