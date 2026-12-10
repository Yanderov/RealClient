package vesence.utils.commands;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.text.Text;
import vesence.utils.chat.ClientChat;

import java.util.List;

import vesence.utils.debug.FreezeWatchdog;

@Environment(EnvType.CLIENT)
public final class DebugCommand implements Command {

   private static final DebugCommand INSTANCE = new DebugCommand();
   private static final List<String> ALIASES = List.of(".debug", ".dbg");

   private DebugCommand() {
   }

   public static DebugCommand getInstance() {
      return INSTANCE;
   }

   @Override
   public String name() {
      return "Debug";
   }

   @Override
   public List<String> aliases() {
      return ALIASES;
   }

   @Override
   public String usage() {
      return ".debug <status|on|off|dump|file|threshold <мс>>";
   }

   @Override
   public String description() {
      return "Сторож зависаний: пишет причину фризов в файл";
   }

   @Override
   public void execute(CommandContext ctx, String args) throws CommandException {
      String sub = args == null ? "" : args.trim().toLowerCase();

      if (sub.isEmpty() || sub.equals("status")) {
         status(ctx);
         return;
      }

      if (sub.equals("on")) {
         FreezeWatchdog.start();
         ctx.sendSuccess("Freeze watchdog enabled. Diagnostics running in background");
         sendFile(ctx, fileLine());
         return;
      }

      if (sub.equals("off")) {
         FreezeWatchdog.stop();
         ctx.sendSuccess("Freeze watchdog disabled.");
         return;
      }

      if (sub.equals("dump")) {
         if (!FreezeWatchdog.isRunning()) {
            FreezeWatchdog.start();
         }
         String path = FreezeWatchdog.dumpNow();
         ctx.sendSuccess("State snapshot written to file:");
         sendFile(ctx, path);
         return;
      }

      if (sub.equals("file")) {
         String path = fileLine();
         Text line = Text.empty()
                 .append(ClientChat.muted("Log file: "))
                 .append(ClientChat.theme(path))
                 .append(ClientChat.actionGap())
                 .append(ClientChat.copyAction("copy", path, ClientChat.ActionTone.NEUTRAL,
                         "Copy log file path"));
         java.io.File file = FreezeWatchdog.getLogFile();
         if (file != null && file.exists()) {
            line = line.copy().append(ClientChat.actionGap())
                    .append(ClientChat.openFileAction("открыть", file, ClientChat.ActionTone.PRIMARY,
                            "Открыть файл журнала"));
         }
         ctx.sendInfo(line);
         return;
      }

      if (sub.startsWith("threshold")) {
         String[] parts = sub.split("\\s+");
         if (parts.length < 2) {
            ctx.sendError("Usage: .debug threshold <ms>");
            return;
         }
         try {
            long ms = Long.parseLong(parts[1]);
            FreezeWatchdog.setFreezeThresholdMs(ms);
            ctx.sendSuccess("Freeze threshold = " + FreezeWatchdog.getFreezeThresholdMs() + " ms");
         } catch (NumberFormatException e) {
            ctx.sendError("Threshold must be a number (ms): .debug threshold 300");
         }
         return;
      }

      ctx.sendInfo("Usage: " + usage());
   }

   private void status(CommandContext ctx) {
      ctx.sendInfo("Diagnostics state");
      ctx.sendEntry(ClientChat.Icon.DEBUG, Text.empty()
              .append(ClientChat.muted("state "))
              .append(ClientChat.state(FreezeWatchdog.isRunning() ? "enabled" : "disabled", FreezeWatchdog.isRunning()))
              .append(ClientChat.secondary("  •  "))
              .append(ClientChat.muted(FreezeWatchdog.statusLine())));
      sendFile(ctx, fileLine());
      ctx.sendInfo("Hint: .debug dump — take a snapshot now; .debug threshold <ms> — threshold.");
   }

   private String fileLine() {
      java.io.File f = FreezeWatchdog.getLogFile();
      return f == null ? "(появится при первом событии)" : f.getAbsolutePath();
   }

   private void sendFile(CommandContext ctx, String path) {
      net.minecraft.text.MutableText line = Text.empty()
              .append(ClientChat.muted("file "))
              .append(ClientChat.theme(path))
              .append(ClientChat.actionGap())
              .append(ClientChat.copyAction("copy", path, ClientChat.ActionTone.NEUTRAL,
                      "Copy log file path"));
      java.io.File file = FreezeWatchdog.getLogFile();
      if (file != null && file.exists()) {
         line.append(ClientChat.actionGap())
                 .append(ClientChat.openFileAction("открыть", file, ClientChat.ActionTone.PRIMARY,
                         "Открыть файл журнала"));
      }
      ctx.sendEntry(ClientChat.Icon.DEBUG, line);
   }
}
