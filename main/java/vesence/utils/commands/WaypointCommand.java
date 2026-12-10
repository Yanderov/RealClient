package vesence.utils.commands;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Heightmap;
import vesence.utils.chat.ClientChat;
import vesence.utils.rwevent.EventTracker;
import vesence.utils.waypoint.EventWaypointStorage;
import vesence.utils.waypoint.Waypoint;
import vesence.utils.waypoint.WaypointManager;

import java.util.List;
import java.util.Locale;

@Environment(EnvType.CLIENT)
public final class WaypointCommand implements Command {
   private static final WaypointCommand INSTANCE = new WaypointCommand();
   private static final List<String> ALIASES = List.of(".way", ".waypoint", ".wp");

   private WaypointCommand() {}
   public static WaypointCommand getInstance() { return INSTANCE; }
   @Override public String name() { return "Waypoint"; }
   @Override public List<String> aliases() { return ALIASES; }
   @Override public String usage() { return ".way <add <name> [x y z|x z]|remove <name>|delete [name]|event [name]|<x> <y> <z>|<x> <z>|list|clear>"; }
   @Override public String description() { return "Управление метками в мире"; }

   @Override
   public void execute(CommandContext ctx, String args) throws CommandException {
      WaypointManager manager = WaypointManager.getInstance();
      if (args == null || args.isBlank()) {
         ctx.sendInfo("Usage: " + usage());
         return;
      }

      String[] parts = args.trim().split("\\s+");
       if (isNumber(parts[0])) {
          addByCoords(ctx, manager, parts);
          return;
       }
      switch (parts[0].toLowerCase(Locale.ROOT)) {
         case "add" -> add(ctx, manager, parts);
         case "remove", "rem", "del" -> remove(ctx, manager, parts);
          case "delete" -> deleteEvent(ctx, parts);
          case "event" -> goToEvent(ctx, parts);
         case "list", "ls" -> list(ctx, manager);
         case "clear" -> {
            int count = manager.clear();
            ctx.sendSuccess(Text.empty().append(ClientChat.muted("Markers removed: ")).append(ClientChat.theme(String.valueOf(count))));
         }
         default -> ctx.sendInfo("Usage: " + usage());
      }
   }

   private void add(CommandContext ctx, WaypointManager manager, String[] parts) {
      if (parts.length < 2) {
         ctx.sendError("Usage: .way add <name> [x y z|x z]");
         return;
      }
      String name = parts[1];
      double x;
      double y;
      double z;
      if (parts.length == 4) {
          // <name> <x> <z>: y taken from the player
          MinecraftClient client = ctx.client();
          if (client.player == null) {
             ctx.sendError("Player not found — specify coordinates manually");
             return;
          }
          try {
             x = Double.parseDouble(parts[2]);
             z = Double.parseDouble(parts[3]);
             y = surfaceY(client, x, z);
          } catch (NumberFormatException exception) {
             ctx.sendError("Coordinates must be numbers: .way add <name> <x> <z>");
             return;
          }
       } else if (parts.length >= 5) {
         try {
            x = Double.parseDouble(parts[2]);
            y = Double.parseDouble(parts[3]);
            z = Double.parseDouble(parts[4]);
         } catch (NumberFormatException exception) {
            ctx.sendError("Coordinates must be numbers: .way add <name> <x> <y> <z>");
            return;
         }
      } else {
         MinecraftClient client = ctx.client();
         if (client.player == null) {
            ctx.sendError("Player not found — specify coordinates manually");
            return;
         }
         BlockPos pos = client.player.getBlockPos();
         x = pos.getX(); y = pos.getY(); z = pos.getZ();
      }
      manager.add(name, x, y, z);
       ctx.sendSuccess(Text.empty()
               .append(ClientChat.muted("Marker ")).append(ClientChat.theme(name))
               .append(ClientChat.muted(": ")).append(ClientChat.theme(coords(x, y, z))));
   }

   private void remove(CommandContext ctx, WaypointManager manager, String[] parts) {
      if (parts.length < 2) {
         // No name: delete the nearest manual waypoint, or the event markers when there are none.
         var player = ctx.client().player;
         Waypoint nearest = null;
         double best = Double.MAX_VALUE;
         if (player != null) {
            for (Waypoint w : manager.getWaypoints()) {
               double d = player.getEntityPos().squaredDistanceTo(new Vec3d(w.x, w.y, w.z));
               if (d < best) {
                  best = d;
                  nearest = w;
               }
            }
         }
         if (nearest != null && manager.remove(nearest.name)) {
            ctx.sendSuccess(Text.empty().append(ClientChat.muted("Marker ")).append(ClientChat.theme(nearest.name)).append(ClientChat.muted(" removed")));
            return;
         }
         deleteEvent(ctx, parts);
         return;
      }
      String name = parts[1];
      if (manager.remove(name)) {
         ctx.sendSuccess(Text.empty().append(ClientChat.muted("Marker ")).append(ClientChat.theme(name)).append(ClientChat.muted(" removed")));
      } else {
         // Not a manual waypoint: try the event markers before giving up.
         deleteEvent(ctx, parts);
      }
   }

   private void list(CommandContext ctx, WaypointManager manager) {
      List<Waypoint> all = manager.getWaypoints();
      if (all.isEmpty()) {
         ctx.sendInfo("No markers");
         return;
      }
       ctx.sendInfo(Text.empty().append(ClientChat.muted("Markers: ")).append(ClientChat.theme(String.valueOf(all.size()))));
       for (Waypoint waypoint : all) {
          ctx.sendEntry(ClientChat.Icon.WAYPOINT, Text.empty()
                  .append(ClientChat.theme(waypoint.name))
                  .append(ClientChat.secondary("  •  "))
                  .append(ClientChat.muted(coords(waypoint.x, waypoint.y, waypoint.z))));
       }
   }

   /** .waypoint event [name]: put a waypoint + GPS compass on the event (nearest active one,
    *  or the named one), exactly like the auto-GPS from chat announcements. */
   private void goToEvent(CommandContext ctx, String[] parts) {
      String wanted = parts.length >= 2
            ? String.join(" ", java.util.Arrays.copyOfRange(parts, 1, parts.length)) : null;
      EventTracker.Entry found = null;
      if (wanted == null) {
         found = EventTracker.nearest();
      } else {
         for (EventTracker.Entry entry : EventTracker.entries()) {
            if (entry.hasCoords() && entry.name().equalsIgnoreCase(wanted)) {
               found = entry;
               break;
            }
         }
         if (found == null) {
            for (EventTracker.Entry entry : EventTracker.entries()) {
               if (entry.hasCoords() && entry.name().toLowerCase(Locale.ROOT).contains(wanted.toLowerCase(Locale.ROOT))) {
                  found = entry;
                  break;
               }
            }
         }
      }
      String name;
      int x, y, z;
      if (found != null) {
         name = found.name();
         x = found.x();
         y = found.y();
         z = found.z();
      } else {
         // Fall back to the nearest stored event marker (tracker may have expired it already).
         EventWaypointStorage.Entry stored = null;
         double best = Double.MAX_VALUE;
         var player = ctx.client().player;
         for (EventWaypointStorage.Entry marker : EventWaypointStorage.getInstance().getWaypoints().values()) {
            if (wanted != null && !marker.getName().equalsIgnoreCase(wanted)
                  && !marker.getName().toLowerCase(Locale.ROOT).contains(wanted.toLowerCase(Locale.ROOT))) {
               continue;
            }
            double dist = player == null ? 0.0
                  : player.getEntityPos().squaredDistanceTo(new Vec3d(marker.getX(), marker.getY(), marker.getZ()));
            if (dist < best) {
               best = dist;
               stored = marker;
            }
         }
         if (stored == null) {
            ctx.sendError(wanted == null ? "No active event with coordinates" : "Event marker " + wanted + " not found");
            return;
         }
         name = stored.getName();
         x = stored.getX();
         y = stored.getY();
         z = stored.getZ();
      }
      EventWaypointStorage.getInstance().addEventWaypointSilent(name, "", x, y, z);
      vesence.utils.gps.GpsController.go(x, z, name);
      ctx.sendSuccess(Text.empty()
            .append(ClientChat.muted("GPS to ")).append(ClientChat.theme(name))
            .append(ClientChat.muted(": ")).append(ClientChat.theme(coords(x, y, z))));
   }

   /** .waypoint delete [name]: remove event marker(s) (and their tracker entries). */
    private void deleteEvent(CommandContext ctx, String[] parts) {
       EventWaypointStorage storage = EventWaypointStorage.getInstance();
       if (parts.length < 2) {
          var names = storage.getWaypoints().values().stream()
                .map(EventWaypointStorage.Entry::getName).distinct().toList();
          if (names.isEmpty()) {
             ctx.sendError("No event marker");
             return;
          }
          storage.clearEventWaypoints();
          names.forEach(EventTracker::remove);
          ctx.sendSuccess(Text.empty().append(ClientChat.muted("Event markers removed: ")).append(ClientChat.theme(String.valueOf(names.size()))));
          return;
       }
       String name = parts[1];
       boolean removed = storage.removeEventWaypoint(name);
       EventTracker.remove(name);
       if (removed) {
          ctx.sendSuccess(Text.empty().append(ClientChat.muted("Event marker ")).append(ClientChat.theme(name)).append(ClientChat.muted(" removed")));
       } else if (WaypointManager.getInstance().remove(name)) {
          ctx.sendSuccess(Text.empty().append(ClientChat.muted("Marker ")).append(ClientChat.theme(name)).append(ClientChat.muted(" removed")));
       } else {
          ctx.sendError(Text.empty().append(ClientChat.muted("Event marker ")).append(ClientChat.theme(name)).append(ClientChat.muted(" not found")));
       }
    }

    /** .waypoint <x> <y> <z> / .waypoint <x> <z>: drop a manual marker at the given coordinates. */
    private void addByCoords(CommandContext ctx, WaypointManager manager, String[] parts) {
       double x;
       double y;
       double z;
       try {
          x = Double.parseDouble(parts[0]);
          if (parts.length >= 3) {
             y = Double.parseDouble(parts[1]);
             z = Double.parseDouble(parts[2]);
          } else if (parts.length == 2) {
             var client = ctx.client();
             if (client.player == null) {
                ctx.sendError("Player not found — specify Y as the third number");
                return;
             }
             z = Double.parseDouble(parts[1]);
             y = surfaceY(client, x, z);
          } else {
             ctx.sendInfo("Usage: " + usage());
             return;
          }
       } catch (NumberFormatException exception) {
          ctx.sendError("Coordinates must be numbers: .way <x> <y> <z> or .way <x> <z>");
          return;
       }
       String name = uniqueName(manager);
       manager.add(name, x, y, z);
       ctx.sendSuccess(Text.empty()
             .append(ClientChat.muted("Marker ")).append(ClientChat.theme(name))
             .append(ClientChat.muted(": ")).append(ClientChat.theme(coords(x, y, z))));
    }

    /** Surface height at x/z when the chunk is loaded (for the two-coordinate forms), else the player's Y. */
    private static double surfaceY(MinecraftClient client, double x, double z) {
       int bx = (int) Math.floor(x);
       int bz = (int) Math.floor(z);
       if (client.world != null && client.world.getChunkManager().isChunkLoaded(bx >> 4, bz >> 4)) {
          return client.world.getTopY(Heightmap.Type.MOTION_BLOCKING, bx, bz);
       }
       return client.player != null ? client.player.getBlockY() : 64;
    }

    private static String uniqueName(WaypointManager manager) {
       for (int i = 1; ; i++) {
          String candidate = "wp" + i;
          String name = candidate;
          if (manager.getWaypoints().stream().noneMatch(w -> w.name.equals(name))) return name;
       }
    }

    private static boolean isNumber(String s) {
       try {
          Double.parseDouble(s);
          return true;
       } catch (RuntimeException ignored) {
          return false;
       }
    }

    private static String coords(double x, double y, double z) {
      return (int) Math.floor(x) + ", " + (int) Math.floor(y) + ", " + (int) Math.floor(z);
   }
}
