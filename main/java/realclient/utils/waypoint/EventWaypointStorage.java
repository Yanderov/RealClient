package realclient.utils.waypoint;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import realclient.event.EventInit;
import realclient.event.impl.EventChangeWorld;
import realclient.event.render.EventScreenPre;
import realclient.renderengine.render.Renderer2D;
import realclient.utils.other.Mathf;
import realclient.utils.rwevent.EventTracker;
import realclient.utils.notifications.NotificationPreset;
import realclient.utils.notifications.Notifications;
import realclient.utils.render.ColorUtil;
import realclient.utils.render.text.FontObject;
import realclient.utils.render.text.FontRegistry;
import realclient.utils.render.text.TextRenderer;

import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Environment(EnvType.CLIENT)
public final class EventWaypointStorage {

   private static final EventWaypointStorage INSTANCE = new EventWaypointStorage();

   public static EventWaypointStorage getInstance() {
      return INSTANCE;
   }

   private static final Identifier WAYPOINT_ICON = Identifier.of("realclient", "textures/events/waypoint.png");
   private static final Identifier ICON_MAYAK = Identifier.of("realclient", "textures/events/may.png");
   private static final Identifier ICON_VULKAN = Identifier.of("realclient", "textures/events/vul.png");
   private static final Identifier ICON_METEOR = Identifier.of("realclient", "textures/events/met.png");
   private static final Identifier ICON_GEYSER = Identifier.of("realclient", "textures/events/gez.png");

   private final MinecraftClient mc = MinecraftClient.getInstance();
   private final Map<String, Entry> waypoints = new ConcurrentHashMap<>();

   private EventWaypointStorage() {
   }

   public void addEventWaypoint(String name, String rarity, int x, int y, int z) {
      this.addEventWaypointInternal(name, rarity, x, y, z, true);
   }

   public void addEventWaypointSilent(String name, String rarity, int x, int y, int z) {
      this.addEventWaypointInternal(name, rarity, x, y, z, false);
   }

   /** Two announcements of the same event closer than this are one event (repeated message / updated coords). */
   private static final int SAME_EVENT_RADIUS = 48;

    /** How long a finished event's marker stays up after the event ends (3 minutes). */
    private static final long COMPLETED_GRACE_MS = 180_000L;

   private void addEventWaypointInternal(String name, String rarity, int x, int y, int z, boolean notify) {
      // Every event gets its own marker. This used to clear all markers first and key them by name only,
      // so only the last announced event (and only one per name) ever had a marker.
      String key = null;
      for (Map.Entry<String, Entry> existing : this.waypoints.entrySet()) {
         Entry e = existing.getValue();
         if (e.name.equalsIgnoreCase(name)
               && Math.abs(e.x - x) <= SAME_EVENT_RADIUS && Math.abs(e.z - z) <= SAME_EVENT_RADIUS) {
            key = existing.getKey();
            break;
         }
      }
      boolean known = key != null;
      if (key == null) {
         // A re-announcement with new coordinates is the same event moved: drop the old marker
         // instead of leaving a stale one until its TTL runs out.
         this.waypoints.entrySet().removeIf(existing -> existing.getValue().name.equalsIgnoreCase(name));
         key = name + " @" + x + "," + z;
      }
      this.waypoints.put(key, new Entry(name, x, y, z, rarity == null ? "" : rarity, System.currentTimeMillis()));
      if (known) return; // same event announced again: refresh silently
      if (notify && mc.player != null) {
         net.minecraft.text.MutableText body = net.minecraft.text.Text.empty()
                 .append(realclient.utils.chat.ClientChat.theme(name));
         if (rarity != null && !rarity.isEmpty()) {
            body.append(realclient.utils.chat.ClientChat.secondary("  •  "))
                    .append(realclient.utils.chat.ClientChat.theme(rarity));
         }
         body.append(realclient.utils.chat.ClientChat.secondary("  •  "))
                 .append(realclient.utils.chat.ClientChat.muted(x + ", " + y + ", " + z))
                 .append(realclient.utils.chat.ClientChat.secondary("  •  "))
                 .append(realclient.utils.chat.ClientChat.state("detected", true))
                 .append(realclient.utils.chat.ClientChat.actionGap())
                 .append(realclient.utils.chat.ClientChat.copyAction("coordinates", x + " " + y + " " + z,
                         realclient.utils.chat.ClientChat.ActionTone.NEUTRAL, "Copy event coordinates"))
                 .append(realclient.utils.chat.ClientChat.actionGap())
                 .append(realclient.utils.chat.ClientChat.suggestAction("delete", ".event remove " + name,
                         realclient.utils.chat.ClientChat.ActionTone.DANGER, "Insert event remove command"));
         realclient.utils.chat.ClientChat.entry("EventParser", realclient.utils.chat.ClientChat.Icon.EVENT, body);
      }
   }

   public void clearEventWaypoints() {
      this.waypoints.clear();
   }

   public boolean removeEventWaypoint(String name) {
      if (name == null || name.isBlank()) return false;
      String wanted = name.trim();
      return this.waypoints.entrySet().removeIf(entry -> entry.getKey().equalsIgnoreCase(wanted)
              || entry.getValue().name.equalsIgnoreCase(wanted));
   }

   public void clearAll() {
      this.waypoints.clear();
   }

   public boolean isEmpty() {
      return this.waypoints.isEmpty();
   }

   public int size() {
      return this.waypoints.size();
   }

   public Map<String, Entry> getWaypoints() {
      return this.waypoints;
   }

   public void tickEventWaypoints() {
      Iterator<Map.Entry<String, Entry>> iterator = this.waypoints.entrySet().iterator();
      while (iterator.hasNext()) {
         Map.Entry<String, Entry> entry = iterator.next();
         Entry waypoint = entry.getValue();
         // The marker lives as long as the announced event, then lingers for a grace period
         // (boss killed, spot still worth visiting), then expires. Removable any time via
          // .waypoint delete / .waypoint event.
         if (EventTracker.contains(waypoint.name, waypoint.x, waypoint.z)) {
             waypoint.completedAt = 0L;
             continue;
          }
          long now = System.currentTimeMillis();
          if (waypoint.completedAt == 0L) {
             waypoint.completedAt = now;
             continue;
          }
          if (now - waypoint.completedAt < COMPLETED_GRACE_MS) continue;
         iterator.remove();
         Notifications.show(NotificationPreset.EVENT_REMOVED,
               waypoint.name + " · finished · "
                     + waypoint.x + ", " + waypoint.y + ", " + waypoint.z);
      }
   }

   private String lastDimension;

   /** Markers belong to a dimension: their coordinates mean nothing in another one.
    *  Same-dimension teleports (RTP, respawn) fire the same event but must keep markers. */
   @EventInit
   public void onWorldChange(EventChangeWorld event) {
      String now = this.mc.world == null ? null
            : this.mc.world.getRegistryKey().getValue().toString();
      if (now != null && now.equals(this.lastDimension)) return;
      this.lastDimension = now;
      this.clearEventWaypoints();
   }

   private long lastTickAt;

   @EventInit
   public void onRender(EventScreenPre event) {
      long now = System.currentTimeMillis();
      if (now - this.lastTickAt >= 1000L) {
         this.lastTickAt = now;
         this.tickEventWaypoints(); // was never called: markers never expired
      }
      if (mc.player == null || mc.world == null || this.waypoints.isEmpty()) {
         return;
      }

      Renderer2D renderer = event.renderer();
      FontObject titleFont = FontRegistry.SF_MEDIUM;
      FontObject smallFont = FontRegistry.SF_MEDIUM;
      if (titleFont == null || smallFont == null) {
         return;
      }

      float scale = (float) Mathf.getScaleFactor();
      Camera camera = mc.gameRenderer.getCamera();
      Vec3d camPos = camera.getCameraPos();

      double yawRad = Math.toRadians(camera.getYaw());
      double pitchRad = Math.toRadians(camera.getPitch());
      double cosPitch = Math.cos(pitchRad);
      double fx = -Math.sin(yawRad) * cosPitch;
      double fy = -Math.sin(pitchRad);
      double fz = Math.cos(yawRad) * cosPitch;

      int themeColor = Renderer2D.ColorUtil.getClientColor();

      for (Map.Entry<String, Entry> mapEntry : this.waypoints.entrySet()) {
         Entry waypoint = mapEntry.getValue();
         int markerY = this.markerY(waypoint);
         Vec3d worldPos = new Vec3d(waypoint.x + 0.5, markerY + 1.5, waypoint.z + 0.5);

         double dx = worldPos.x - camPos.x;
         double dy = worldPos.y - camPos.y;
         double dz = worldPos.z - camPos.z;
         double dot = dx * fx + dy * fy + dz * fz;
         if (dot <= 0.05) {
            continue;
         }

         Vec3d screen = Mathf.worldSpaceToScreenSpace(worldPos);
         if (screen == null || !Float.isFinite((float) screen.x) || !Float.isFinite((float) screen.y)) {
            continue;
         }

         int distance = (int) camPos.distanceTo(new Vec3d(waypoint.x + 0.5, markerY, waypoint.z + 0.5));
         float cx = (float) screen.x * scale;
         float cy = (float) screen.y * scale;

         this.renderEventWaypoint(renderer, titleFont, smallFont, cx, cy,
               waypoint.name, waypoint.rarity, distance + "m", themeColor, event.viewportHeight() / 1080.0F);
      }
   }

   /**
    * Announcements with only "X Z" get y = 80 from the parser. Put such markers on the real surface once the
    * chunk is loaded, otherwise they float far above or below the event.
    */
   private int markerY(Entry waypoint) {
      if (waypoint.y != 80) return waypoint.y;
      if (waypoint.surfaceY != Integer.MIN_VALUE) return waypoint.surfaceY;
      if (mc.world != null && mc.world.getChunkManager().isChunkLoaded(waypoint.x >> 4, waypoint.z >> 4)) {
         int top = mc.world.getTopY(net.minecraft.world.Heightmap.Type.MOTION_BLOCKING, waypoint.x, waypoint.z);
         if (top > mc.world.getBottomY()) {
            waypoint.surfaceY = top;
            return top;
         }
      }
      return waypoint.y;
   }

   /** Same look as the notifications: dark rounded plate, icon, divider, name, distance in the client color. */
   private void renderEventWaypoint(Renderer2D renderer, FontObject titleFont, FontObject smallFont,
                                    float cx, float cy, String name, String rarity, String distText, int themeColor,
                                    float s) {
      s = Math.max(0.7F, s);
      float h = 34.0F * s;
      float u = h / 37.0F;
      float titleSize = 26.0F * s;
      float smallSize = 20.0F * s;
      float iconSize = 22.0F * u;
      boolean hasRarity = rarity != null && !rarity.isEmpty();
      String title = hasRarity ? name + " · " + rarity : name;

      float nameW = renderer.measureText(titleFont, title, titleSize).width;
      float distW = renderer.measureText(smallFont, distText, smallSize).width;
      float w = 55.0F * u + nameW + 12.0F * u + distW + 18.0F * u;
      float x = cx - w / 2.0F;
      float y = cy - h / 2.0F;
      float centerY = y + h / 2.0F;

      renderer.rect(x, y, w, h, Math.min(15.0F * u, h / 2.0F), ColorUtil.getColor(29, 27, 27, 217));
      renderer.rect(x + 43.0F * u, y, Math.max(1.0F, u), h, 0.0F, ColorUtil.getColor(255, 255, 255, 14));
      renderer.drawImage(this.getEventIcon(name), x + 20.5F * u - iconSize / 2.0F, centerY - iconSize / 2.0F,
            iconSize, iconSize, themeColor);

      int titleColor = hasRarity ? this.getRarityColor(rarity, 0xFFFFFFFF) : 0xFFFFFFFF;
      renderer.text(titleFont, x + 55.0F * u, centerY + FontRegistry.centeredBaselineOffset(titleFont, 'H', titleSize),
            titleSize, title, hasRarity ? 0xFFFFFFFF : titleColor);
      renderer.text(smallFont, x + w - 18.0F * u - distW,
            centerY + FontRegistry.centeredBaselineOffset(smallFont, '0', smallSize), smallSize, distText, themeColor);
   }

   private Identifier getEventIcon(String name) {
      String lower = name.toLowerCase();
      if (lower.contains("маяк")) {
         return ICON_MAYAK;
      } else if (lower.contains("вулкан")) {
         return ICON_VULKAN;
      } else if (lower.contains("метеор")) {
         return ICON_METEOR;
      } else {
         return lower.contains("гейзер") ? ICON_GEYSER : WAYPOINT_ICON;
      }
   }

   private int getRarityColor(String rarity, int fallback) {
      String lower = rarity.toLowerCase();
      if (lower.contains("легенд")) {
         return ColorUtil.getColor(255, 165, 0, 255);
      } else if (lower.contains("элит")) {
         return ColorUtil.getColor(255, 100, 0, 255);
      } else if (lower.contains("эпич")) {
         return ColorUtil.getColor(163, 53, 238, 255);
      } else if (lower.contains("редк")) {
         return ColorUtil.getColor(0, 112, 221, 255);
      } else if (lower.contains("необыч") || lower.contains("солид")) {
         return ColorUtil.getColor(30, 200, 30, 255);
      } else {
         return lower.contains("обычн") ? ColorUtil.getColor(160, 160, 160, 255) : fallback;
      }
   }

   public static final class Entry {
      private final String name;
      private final int x;
      private final int y;
      private final int z;
      private final String rarity;
      private final long createdAt;
       /** When the event ended (0 while still running); marker expires COMPLETED_GRACE_MS later. */
       private volatile long completedAt;
      /** Terrain height for markers announced without Y (resolved once the chunk is loaded). */
      private volatile int surfaceY = Integer.MIN_VALUE;

      public Entry(String name, int x, int y, int z, String rarity, long createdAt) {
         this.name = name;
         this.x = x;
         this.y = y;
         this.z = z;
         this.rarity = rarity;
         this.createdAt = createdAt;
      }

      public String getName() {
         return this.name;
      }

      public int getX() {
         return this.x;
      }

      public int getY() {
         return this.y;
      }

      public int getZ() {
         return this.z;
      }

      public String getRarity() {
         return this.rarity;
      }

      public long getCreatedAt() {
         return this.createdAt;
      }
   }
}
