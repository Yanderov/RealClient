package realclient.utils.rwevent;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.client.MinecraftClient;

/** Events announced by the server (ReallyWorld chat): coordinates, local start time and countdown. */
public final class EventTracker {
   /** How long an event stays in the list after it started / was announced. */
   private static final long TTL_MS = 20L * 60L * 1000L;
   private static final List<Entry> ENTRIES = new CopyOnWriteArrayList<>();

   private EventTracker() {
   }

   /**
    * @param startsAt  epoch millis when the event starts, 0 when unknown (already running)
    * @param hasCoords false for "starts in N minutes" announcements without coordinates
    */
   public record Entry(String name, int x, int y, int z, long detectedAt, String localTime,
                       long startsAt, boolean hasCoords) {
      public double distance() {
         var player = MinecraftClient.getInstance().player;
         if (player == null || !hasCoords) return -1.0;
         double dx = player.getX() - x;
         double dz = player.getZ() - z;
         return Math.sqrt(dx * dx + dz * dz);
      }

      public long ageSeconds() {
         return Math.max(0L, (System.currentTimeMillis() - detectedAt) / 1000L);
      }

      /** Seconds until the start, or 0 when the event already runs / start is unknown. */
      public long secondsUntilStart() {
         return startsAt <= 0L ? 0L : Math.max(0L, (startsAt - System.currentTimeMillis() + 999L) / 1000L);
      }

      long expiresAt() {
         return Math.max(detectedAt, startsAt) + TTL_MS;
      }
   }

   public static Entry add(String name, int x, int y, int z) {
      return add(name, x, y, z, null);
   }

   /** @param mskTime optional "HH:mm" announced by the server in Moscow time; shown converted to the PC's time zone. */
   public static Entry add(String name, int x, int y, int z, String mskTime) {
      Entry previous = find(name);
      long startsAt = previous != null && previous.startsAt() > System.currentTimeMillis() ? previous.startsAt() : 0L;
      ENTRIES.removeIf(e -> e.name().equals(name));
      String local = startsAt > 0L ? formatLocal(startsAt) : toLocalTime(mskTime);
      Entry entry = new Entry(name, x, y, z, System.currentTimeMillis(), local, startsAt, true);
      ENTRIES.add(entry);
      return entry;
   }

   /** An announcement like "AirDrop starts in 5 minutes": no coordinates yet, only a countdown. */
   public static Entry addUpcoming(String name, long startsAt) {
      Entry previous = find(name);
      ENTRIES.removeIf(e -> e.name().equals(name));
      Entry entry = previous != null && previous.hasCoords()
            ? new Entry(name, previous.x(), previous.y(), previous.z(), System.currentTimeMillis(), formatLocal(startsAt), startsAt, true)
            : new Entry(name, 0, 0, 0, System.currentTimeMillis(), formatLocal(startsAt), startsAt, false);
      ENTRIES.add(entry);
      return entry;
   }

   private static Entry find(String name) {
      for (Entry entry : ENTRIES) {
         if (entry.name().equals(name)) return entry;
      }
      return null;
   }

   private static String formatLocal(long epochMillis) {
      return java.time.Instant.ofEpochMilli(epochMillis).atZone(java.time.ZoneId.systemDefault())
            .format(java.time.format.DateTimeFormatter.ofPattern("HH:mm"));
   }

   private static String toLocalTime(String mskTime) {
      java.time.format.DateTimeFormatter fmt = java.time.format.DateTimeFormatter.ofPattern("HH:mm");
      try {
         if (mskTime != null) {
            java.time.LocalTime t = java.time.LocalTime.parse(mskTime.length() == 4 ? "0" + mskTime : mskTime);
            return java.time.ZonedDateTime.now(java.time.ZoneId.of("Europe/Moscow")).with(t)
                  .withZoneSameInstant(java.time.ZoneId.systemDefault()).format(fmt);
         }
      } catch (RuntimeException ignored) {
      }
      return java.time.LocalTime.now().format(fmt);
   }

   public static void clear() {
      ENTRIES.clear();
   }

   /** Removes an announced event early (cancelled, finished or deleted by the player). */
   public static boolean remove(String name) {
      return name != null && ENTRIES.removeIf(e -> e.name().equalsIgnoreCase(name));
   }

   /** True while the event with this name and location is still tracked (and not expired). */
   public static boolean contains(String name, int x, int z) {
      long now = System.currentTimeMillis();
      for (Entry entry : ENTRIES) {
         if (now <= entry.expiresAt() && entry.name().equalsIgnoreCase(name)
               && entry.x() == x && entry.z() == z) {
            return true;
         }
      }
      return false;
   }

   /** Upcoming events first (soonest start), then running ones by distance; expired ones removed. */
   public static List<Entry> entries() {
      long now = System.currentTimeMillis();
      ENTRIES.removeIf(e -> now > e.expiresAt());
      List<Entry> copy = new ArrayList<>(ENTRIES);
      copy.sort(Comparator.comparingLong((Entry e) -> e.secondsUntilStart() > 0 ? 0 : 1)
            .thenComparingLong(Entry::secondsUntilStart)
            .thenComparingDouble(e -> e.distance() < 0 ? Double.MAX_VALUE : e.distance()));
      return copy;
   }

   /** Nearest event that has coordinates (for .gps event). */
   public static Entry nearest() {
      for (Entry entry : entries()) {
         if (entry.hasCoords()) return entry;
      }
      return null;
   }
}
