package vesence.module.impl.misc;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.network.packet.s2c.play.ChatMessageS2CPacket;
import net.minecraft.network.packet.s2c.play.GameMessageS2CPacket;
import net.minecraft.network.packet.s2c.play.ProfilelessChatMessageS2CPacket;
import vesence.event.EventInit;
import vesence.event.impl.EventPacket;
import vesence.module.api.Category;
import vesence.module.api.IModule;
import vesence.module.api.Module;
import vesence.module.api.setting.Setting;
import vesence.module.api.setting.impl.BooleanSetting;
import vesence.utils.chat.ClientChat;
import vesence.utils.gps.GpsController;
import vesence.utils.rwevent.EventTracker;
import vesence.utils.waypoint.EventWaypointStorage;

/**
 * Reads event announcements from chat, adds a waypoint and feeds the Events HUD.
 */
@IModule(name = "EventHelper", description = "Ивенты RW: метки, HUD и GPS", category = Category.MISC, bind = -1)
@Environment(EnvType.CLIENT)
public final class EventHelper extends Module {
   private static final Map<String, String> EVENT_NAMES = new LinkedHashMap<>();
   private static final Pattern CLOCK = Pattern.compile("\\b(\\d{1,2}:\\d{2})\\b");
   private static final Pattern NUMBERS = Pattern.compile("-?\\d+");
   private static final Pattern COORDINATE_RUN =
           Pattern.compile("(-?\\d+)[\\s,;]+(-?\\d+)(?:[\\s,;]+(-?\\d+)(?![\\d.:]|\\s*(?:с|сек|м|мин|ч)(?!\\p{L})))?");
   private static final Pattern AXIS_COORDINATE = Pattern.compile("(?i)\\b([xyz])\\s*(?:[:=]\\s*)?(-?\\d+)");
   private static final Pattern BRACKET_COORDINATES = Pattern.compile("\\[\\s*(-?\\d+)\\s*[;,]\\s*(-?\\d+)(?:\\s*[;,]\\s*(-?\\d+))?\\s*\\]");

   static {
      EVENT_NAMES.put("аирдроп", "Аирдроп");
      EVENT_NAMES.put("аир дроп", "Аирдроп");
      EVENT_NAMES.put("airdrop", "Аирдроп");
      EVENT_NAMES.put("тёмная башня", "Тёмная башня");
      EVENT_NAMES.put("темная башня", "Тёмная башня");
      EVENT_NAMES.put("таинственная бочка", "Таинственная бочка");
      EVENT_NAMES.put("подпольный рынок", "Подпольный рынок");
      EVENT_NAMES.put("состязание", "Состязание");
      EVENT_NAMES.put("захват талисмана", "Захват талисмана");
      EVENT_NAMES.put("битва с боссом", "Битва с боссом");
      EVENT_NAMES.put("защита особняка", "Защита особняка");
      EVENT_NAMES.put("метеорит", "Метеорит");
      EVENT_NAMES.put("маяк", "Маяк");
      EVENT_NAMES.put("вулкан", "Вулкан");
      EVENT_NAMES.put("гейзер", "Гейзер");
      EVENT_NAMES.put("алтарь", "Алтарь нежити");
      EVENT_NAMES.put("мистик", "Мистик");
      EVENT_NAMES.put("адская резня", "Адская резня");
      EVENT_NAMES.put("смертельный сундук", "Смертельный сундук");
   }

   private final BooleanSetting autoWaypoint = new BooleanSetting("Авто-метка", true)
           .description("Ставить метку на ивент");
   private final BooleanSetting autoGps = new BooleanSetting("Авто-GPS", true)
           .description("Показывать компасную стрелку к новому ивенту");

   private static final Pattern COUNTDOWN_WORDS = Pattern.compile(
           "(через|начн[её]тся|до начала|до старта|осталось|стартует|появится|появ[ия]тся|начало через)");
   private static final Pattern COUNTDOWN_MMSS = Pattern.compile("\\b(\\d{1,2}):(\\d{2})\\b");
   private static final Pattern COUNTDOWN_HOURS = Pattern.compile("(\\d+)\\s*(ч|час)");
   private static final Pattern COUNTDOWN_MINUTES = Pattern.compile("(\\d+)\\s*(м|мин)");
   private static final Pattern COUNTDOWN_SECONDS = Pattern.compile("(\\d+)\\s*(с|сек)");

   /** Milliseconds until the event starts when the message is a countdown ("через 4 мин 30 сек", "до начала 04:30"), else 0. */
   static long parseCountdown(String lower) {
      if (!COUNTDOWN_WORDS.matcher(lower).find()) return 0L;
      long total = 0L;
      Matcher hours = COUNTDOWN_HOURS.matcher(lower);
      if (hours.find()) total += Long.parseLong(hours.group(1)) * 3_600_000L;
      Matcher minutes = COUNTDOWN_MINUTES.matcher(lower);
      if (minutes.find()) total += Long.parseLong(minutes.group(1)) * 60_000L;
      Matcher seconds = COUNTDOWN_SECONDS.matcher(lower);
      if (seconds.find()) total += Long.parseLong(seconds.group(1)) * 1_000L;
      if (total == 0L) {
         Matcher mmss = COUNTDOWN_MMSS.matcher(lower);
         if (mmss.find()) total = Long.parseLong(mmss.group(1)) * 60_000L + Long.parseLong(mmss.group(2)) * 1_000L;
      }
      return total;
   }

   /** "HH:mm" in Moscow time -> epoch millis of its next occurrence (a time more than 30 min ago means tomorrow). */
   static long mskClockToEpoch(String hhmm) {
      try {
         java.time.LocalTime time = java.time.LocalTime.parse(hhmm.length() == 4 ? "0" + hhmm : hhmm);
         java.time.ZoneId msk = java.time.ZoneId.of("Europe/Moscow");
         java.time.ZonedDateTime now = java.time.ZonedDateTime.now(msk);
         java.time.ZonedDateTime at = now.with(time).withSecond(0).withNano(0);
         if (at.isBefore(now.minusMinutes(30))) at = at.plusDays(1);
         return at.toInstant().toEpochMilli();
      } catch (RuntimeException ignored) {
         return 0L;
      }
   }

   public EventHelper() {
      this.defaultEnabled = true;
      addSettings(new Setting[]{autoWaypoint, autoGps});
      // On for fresh installs: event waypoints/GPS must work out of the box. A saved
      // config that disables this module is applied after construction and wins.
      setState(true);
   }

   @Override
   public void onDisable() {
      // Event markers are transient: switching the parser off must not leave them in the world.
      EventWaypointStorage.getInstance().clearEventWaypoints();
      super.onDisable();
   }

   @EventInit
   public void onPacket(EventPacket event) {
      if (!event.isReceive() || mc.player == null) return;
      String content = packetText(event.getPacket());
      if (content == null) return;

      // "/events" answers with several lines in one message: handle every line on its own
      String[] lines = content.split("\\R");
      for (int i = 0; i < lines.length; i++) {
         String line = lines[i];
         if (line.isBlank()) continue;

         // Some announcements put the event name and its coordinates in adjacent chat lines.
         // Join only when the next line has an explicit coordinate marker, so /events schedules
         // and unrelated chat numbers cannot be mistaken for an event location.
         if (containsEventName(line) && !hasCoordinateMarker(line)) {
            for (int next = i + 1; next < Math.min(lines.length, i + 3); next++) {
               if (hasCoordinateMarker(lines[next])) {
                  line = line + " " + lines[next];
                  i = next;
                  break;
               }
            }
         }
         handleLine(line);
      }
   }

   private static boolean containsEventName(String text) {
      String lower = text.toLowerCase(Locale.ROOT);
      return EVENT_NAMES.keySet().stream().anyMatch(lower::contains);
   }

   private static boolean hasCoordinateMarker(String text) {
      String lower = text.toLowerCase(Locale.ROOT);
      return coordinateWordIndex(lower) >= 0
              || AXIS_COORDINATE.matcher(text).find()
              || BRACKET_COORDINATES.matcher(text).find();
   }

   private static String packetText(net.minecraft.network.packet.Packet<?> packet) {
      if (packet instanceof GameMessageS2CPacket message) {
         return message.overlay() ? null : message.content().getString();
      }
      if (packet instanceof ProfilelessChatMessageS2CPacket message) {
         return message.message().getString();
      }
      if (packet instanceof ChatMessageS2CPacket message) {
         return message.unsignedContent() != null
                 ? message.unsignedContent().getString()
                 : message.body().content();
      }
      return null;
   }

   private static final Pattern BRACKET_NAME = Pattern.compile("\\[([^\\]\\d][^\\]]{2,40})]");
   private static final Pattern ARROW_NAME = Pattern.compile("▶\\s*(.+?)(?:\\s+(?:находится|уже))?\\s+на\\s+координатах");
   /** Last event title seen on its own line ("▍ Название"), used when the coordinates arrive in the next line. */
   private String pendingTitle;
   private long pendingTitleAt;

   /** Name of an event whose name is not in the list: "<Name> » Координаты", "[Name]", "▶ Name на координатах". */
   private String unknownEventName(String text, String lower) {
      if (lower.contains("ваши координаты") || lower.contains("мои координаты") || lower.contains("твои координаты")) return null;
      Matcher arrow = ARROW_NAME.matcher(text);
      if (arrow.find()) return clean(arrow.group(1));
      int sep = text.indexOf('»');
      if (sep > 0) {
         String prefix = clean(text.substring(0, sep));
         // server-system prefix only: player chat has a clan tag, a nickname and decorations before "»"
         if (!prefix.isEmpty() && prefix.length() <= 32 && !prefix.contains("[") && !prefix.contains("*")
               && !prefix.equalsIgnoreCase("ртп") && prefix.matches("[\\p{L} \\-']+")
               && Character.isUpperCase(prefix.charAt(0))) {
            return prefix;
         }
         return null;
      }
      Matcher bracket = BRACKET_NAME.matcher(text);
      if (bracket.find()) return clean(bracket.group(1));
      if (pendingTitle != null && System.currentTimeMillis() - pendingTitleAt < 10000L) return pendingTitle;
      return null;
   }

   /** Announcement verbs that mark a line as an event title (name line of a multi-line announcement). */
   private static boolean isAnnouncementLine(String lower) {
      return lower.contains("появился") || lower.contains("появилась") || lower.contains("появилось")
            || lower.contains("начался") || lower.contains("началась") || lower.contains("началось")
            || lower.contains("стартовал") || lower.contains("ивент") || lower.contains("событие")
            || lower.contains("открылся") || lower.contains("открылась") || lower.contains("открытие");
   }

   /** Title candidate from an announcement line: text after the last "»", announcement verbs stripped. */
   private String announcementTitle(String text) {
      String segment = text.contains("»") ? text.substring(text.lastIndexOf('»') + 1) : text;
      String candidate = clean(segment)
            .replaceFirst("(?i)^(появился|появилась|появилось|начался|началась|началось|стартовал|"
                    + "открылся|открылась|новый ивент|ивент|событие)[:\\s]+", "")
            .trim();
      if (candidate.length() < 3 || candidate.length() > 48) return null;
      if (candidate.startsWith("Редкость") || candidate.startsWith("Уровень лута")
            || candidate.toLowerCase(Locale.ROOT).contains("координат")) {
         return null;
      }
      if (candidate.chars().noneMatch(Character::isUpperCase)) return null;
      return candidate;
   }

   private static String clean(String value) {
      return value.replaceAll("§.", "").replaceAll("[^\\p{L}\\p{Nd} \\-']", " ").replaceAll("\\s+", " ").trim();
   }

   /**
    * Server texts carry legacy colour codes inside the string (the chat log hides them): they split the event
    * name so it was not recognised, and digit codes were read as coordinates. Also normalises odd spaces and
    * dashes servers use around numbers.
    */
   static String plain(String text) {
      return text.replaceAll("§.", "")
              .replace((char) 0x00A0, ' ').replace((char) 0x202F, ' ').replace((char) 0x2009, ' ')
              .replace((char) 0x2212, '-').replace((char) 0x2013, '-')
              .replaceAll("\\p{Cf}", "");
   }

   private void handleLine(String raw) {
      String text = plain(raw);
      String lower = text.toLowerCase(Locale.ROOT);

      String name = null;
      for (Map.Entry<String, String> entry : EVENT_NAMES.entrySet()) {
         if (lower.contains(entry.getKey())) {
            name = entry.getValue();
            break;
         }
      }
      if (name == null) {
         // Multi-line announcements: remember this line's title so the following
         // coordinates-only line can adopt it (announcements arrive as separate packets).
         if (isAnnouncementLine(lower)) {
            String candidate = announcementTitle(text);
            if (candidate != null) {
               pendingTitle = candidate;
               pendingTitleAt = System.currentTimeMillis();
            }
         }
         // events missing from the list above: take the name from the message itself (only when it has coordinates)
         if (text.contains("▍")) {
            String title = clean(text.replace("▍", ""));
            if (!title.isEmpty() && !title.startsWith("Редкость") && !title.startsWith("Уровень лута")) {
               pendingTitle = title;
               pendingTitleAt = System.currentTimeMillis();
            }
         }
         if (!hasCoordinateMarker(text)) return;
         name = unknownEventName(text, lower);
         if (name == null || name.isEmpty()) return;
      }

      // Finished/cancelled events leave the tracker now; the waypoint storage keeps the marker
      // for a 3-minute grace period, then expires it (or the player removes it via
       // .waypoint delete). A start announcement ("завершится через...") is not an end.
      if (isEventEnd(lower)) {
         EventTracker.remove(name);
         // (marker removal is handled by the storage grace period)
         return;
      }

      long countdownMs = parseCountdown(lower);
      int coordsAt = coordinateWordIndex(lower);
      boolean explicitCoordinates = AXIS_COORDINATE.matcher(text).find()
              || BRACKET_COORDINATES.matcher(text).find();
      if (coordsAt < 0 && !explicitCoordinates) {
         pendingTitle = name;
         pendingTitleAt = System.currentTimeMillis();
         addUpcomingOrClock(name, text, countdownMs);
         return;
      }

      int[] coordinates = parseCoordinates(coordsAt >= 0 ? text.substring(coordsAt) : text);
      if (coordinates == null) {
         pendingTitle = name;
         pendingTitleAt = System.currentTimeMillis();
         addUpcomingOrClock(name, text, countdownMs);
         return;
      }
      if (countdownMs > 0L) EventTracker.addUpcoming(name, System.currentTimeMillis() + countdownMs);

       int x = coordinates[0];
       int y = coordinates[1];
       int z = coordinates[2];

      Matcher clock = CLOCK.matcher(text);
      EventTracker.add(name, x, y, z, countdownMs <= 0L && clock.find() ? clock.group(1) : null);
      if (autoWaypoint.get()) {
         EventWaypointStorage.getInstance().addEventWaypoint(name, "", x, y, z);
      }
      if (autoGps.get()) {
         GpsController.go(x, z);
         ClientChat.info("EventHelper", "Compass to \"" + name + "\": x " + x + " z " + z);
      }
   }

   private static boolean isEventEnd(String lower) {
      if (lower.contains("через") || lower.contains("начн") || lower.contains("старт")
            || lower.contains("появится") || lower.contains("появятся")) {
         return false;
      }
      return lower.contains("отмен") || lower.contains("заверш") || lower.contains("закончил")
            || lower.contains("окончен") || lower.contains("cancelled") || lower.contains("canceled")
            || lower.contains("has ended") || lower.contains("event ended");
   }

   private static int coordinateWordIndex(String lower) {
      int index = lower.indexOf("координат");
      if (index < 0) index = lower.indexOf("coordinate");
      if (index < 0) index = lower.indexOf("location");
      if (index < 0) index = lower.indexOf("место:");
      if (index < 0) index = lower.indexOf("позици");
      return index;
   }

   private static void addUpcomingOrClock(String name, String text, long countdownMs) {
      if (countdownMs > 0L) {
         EventTracker.addUpcoming(name, System.currentTimeMillis() + countdownMs);
         return;
      }
      Matcher clock = CLOCK.matcher(text);
      if (clock.find()) {
         long startsAt = mskClockToEpoch(clock.group(1));
         if (startsAt > 0L) EventTracker.addUpcoming(name, startsAt);
      }
   }

   private static int[] parseCoordinates(String text) {
      Integer x = null;
      Integer y = null;
      Integer z = null;
      Matcher axes = AXIS_COORDINATE.matcher(text);
      while (axes.find()) {
         try {
            int value = Integer.parseInt(axes.group(2));
            switch (axes.group(1).toLowerCase(Locale.ROOT)) {
               case "x" -> x = value;
               case "y" -> y = value;
               case "z" -> z = value;
            }
         } catch (NumberFormatException ignored) {
            return null;
         }
      }
      if (x != null && z != null) return new int[]{x, y == null ? 80 : y, z};

      Matcher bracket = BRACKET_COORDINATES.matcher(text);
      if (bracket.find()) {
         try {
            int first = Integer.parseInt(bracket.group(1));
            int second = Integer.parseInt(bracket.group(2));
            if (bracket.group(3) == null) return new int[]{first, 80, second};
            return new int[]{first, second, Integer.parseInt(bracket.group(3))};
         } catch (NumberFormatException ignored) {
            return null;
         }
      }

      // Unlabelled server messages most often list x and z. Ignore later numbers
      // such as a countdown instead of accidentally treating them as coordinates.
      // "Координаты: X Y Z" (three numbers in a row) or "Координаты: X Z" (two). A later number that is not
      // part of the same run (e.g. "через 5 мин") is never taken as the third coordinate.
      Matcher run = COORDINATE_RUN.matcher(text);
      if (run.find()) {
         try {
            int first = Integer.parseInt(run.group(1));
            int second = Integer.parseInt(run.group(2));
            if (run.group(3) != null) return new int[]{first, second, Integer.parseInt(run.group(3))};
            return new int[]{first, 80, second};
         } catch (NumberFormatException ignored) {
            return null;
         }
      }

      Matcher numbers = NUMBERS.matcher(text);
      if (!numbers.find()) return null;
      try {
         int first = Integer.parseInt(numbers.group());
         if (!numbers.find()) return null;
         int second = Integer.parseInt(numbers.group());
         return new int[]{first, 80, second};
      } catch (NumberFormatException ignored) {
         return null;
      }
   }
}
