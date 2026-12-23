package realclient.utils.commands;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import realclient.utils.gps.GpsController;
import realclient.utils.rwevent.EventTracker;

import java.util.List;
import java.util.Locale;

@Environment(EnvType.CLIENT)
public final class GpsCommand implements Command {
   private static final GpsCommand INSTANCE = new GpsCommand();
   private static final List<String> ALIASES = List.of(".gps");

   private GpsCommand() {}
   public static GpsCommand getInstance() { return INSTANCE; }
   @Override public String name() { return "Gps"; }
   @Override public List<String> aliases() { return ALIASES; }
   @Override public String usage() { return ".gps <x> <z> | event | info | off"; }
   @Override public String description() { return "Compass arrow to coordinates or the nearest event"; }

   @Override
   public void execute(CommandContext ctx, String args) throws CommandException {
      String trimmed = args == null ? "" : args.trim();
      if (trimmed.isEmpty()) {
         ctx.sendInfo("Usage: " + usage());
         return;
      }
      String[] parts = trimmed.split("\\s+");
      switch (parts[0].toLowerCase(Locale.ROOT)) {
         case "off", "stop" -> {
            GpsController.stop();
            ctx.sendSuccess("GPS disabled");
         }
         case "info" -> ctx.sendInfo(GpsController.isActive()
                 ? "GPS: x " + GpsController.targetX() + " z " + GpsController.targetZ()
                 : "GPS disabled");
         case "event", "ev" -> {
            EventTracker.Entry entry = EventTracker.nearest();
            if (entry == null) {
               // fall back to the world markers (added by hand or kept longer than the list)
               var marker = realclient.utils.waypoint.EventWaypointStorage.getInstance().getWaypoints().values()
                     .stream().max(java.util.Comparator.comparingLong(realclient.utils.waypoint.EventWaypointStorage.Entry::getCreatedAt))
                     .orElse(null);
               if (marker == null) {
                  ctx.sendError("No events yet");
                  return;
               }
               GpsController.go(marker.getX(), marker.getZ(), marker.getName());
               ctx.sendSuccess("Compass set to \"" + marker.getName() + "»: x " + marker.getX() + " z " + marker.getZ());
               return;
            }
            GpsController.go(entry.x(), entry.z(), entry.name());
            ctx.sendSuccess("Compass set to \"" + entry.name() + "»: x " + entry.x() + " z " + entry.z());
         }
         default -> {
            if (parts.length < 2) {
               ctx.sendError("Usage: " + usage());
               return;
            }
            try {
               int x = (int) Math.round(Double.parseDouble(parts[0].replace(',', '.')));
               int z = (int) Math.round(Double.parseDouble(parts[1].replace(',', '.')));
               GpsController.go(x, z);
               ctx.sendSuccess("Compass set: x " + x + " z " + z);
            } catch (NumberFormatException e) {
               ctx.sendError("Coordinates must be numbers");
            }
         }
      }
   }
}
