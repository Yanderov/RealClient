package vesence.utils.commands;

import java.io.IOException;
import java.util.List;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import vesence.module.impl.misc.StaffCheckerRW;

/** Команда .staffdebug (Phobia StaffDebugCommand): сохранить локальную диагностику поиска стаффа. */
@Environment(EnvType.CLIENT)
public final class StaffDebugCommand implements Command {
   private static final StaffDebugCommand INSTANCE = new StaffDebugCommand();
   private static final List<String> ALIASES = List.of(".staffdebug");

   private StaffDebugCommand() {
   }

   public static StaffDebugCommand getInstance() {
      return INSTANCE;
   }

   @Override
   public String name() {
      return "StaffDebug";
   }

   @Override
   public List<String> aliases() {
      return ALIASES;
   }

   @Override
   public String usage() {
      return ".staffdebug";
   }

   @Override
   public String description() {
      return "Сохраняет локальную диагностику поиска стаффа";
   }

   @Override
   public void execute(CommandContext ctx, String args) throws CommandException {
      StaffCheckerRW module = StaffCheckerRW.getEnabled();
      if (module == null) {
         ctx.sendError("Enable StaffCheckerRW first.");
         return;
      }
      try {
         ctx.sendSuccess("Staff diagnostics saved: " + module.exportDiagnostics());
      } catch (RuntimeException | IOException failure) {
         ctx.sendError("Failed to save staff diagnostics: " + failure.getClass().getSimpleName());
      }
   }
}
