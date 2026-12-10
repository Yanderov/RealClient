package vesence.utils.commands;

import java.util.List;
import java.util.Locale;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import vesence.utils.fakeplayer.FakePlayers;

/** Команда фейк-плеера (порт Phobia FakePlayerCommand): create | elytra | clear. */
@Environment(EnvType.CLIENT)
public final class FakePlayerCommand implements Command {
   private static final FakePlayerCommand INSTANCE = new FakePlayerCommand();
   private static final List<String> ALIASES = List.of(".fakeplayer", ".fake", ".fp");

   private FakePlayerCommand() {
   }

   public static FakePlayerCommand getInstance() {
      return INSTANCE;
   }

   @Override
   public String name() {
      return "FakePlayer";
   }

   @Override
   public List<String> aliases() {
      return ALIASES;
   }

   @Override
   public String usage() {
      return ".fakeplayer create | elytra | clear";
   }

   @Override
   public String description() {
      return "Тестовый фейк-плеер: манекен или полёт на элитрах";
   }

   @Override
   public void execute(CommandContext ctx, String args) throws CommandException {
      String sub = args == null ? "" : args.trim().toLowerCase(Locale.ROOT);
      if (sub.contains(" ")) {
         sub = sub.substring(0, sub.indexOf(' '));
      }
      switch (sub) {
         case "elytra" -> FakePlayers.createElytra();
         case "create", "spawn", "add" -> FakePlayers.create();
         case "clear", "remove", "delete" -> FakePlayers.clear();
         default -> ctx.sendError("Usage: " + usage());
      }
   }
}
