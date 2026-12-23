package realclient.utils.rwevent;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Fixed ReallyWorld event schedule (from the in-game event menu, Moscow time).
 * Every event is always known, so the Events HUD can show the next start in the PC's own time zone.
 */
public final class RwEventSchedule {
   private static final ZoneId MSK = ZoneId.of("Europe/Moscow");
   /** An event counts as running for this long after its start. */
   private static final Duration RUNNING = Duration.ofMinutes(5);

   private record Event(String name, Set<DayOfWeek> days, List<LocalTime> times) {
   }

   /** Next occurrence of one event. */
   public record Next(String name, ZonedDateTime startLocal, boolean running, long secondsLeft) {
   }

   private static final List<Event> EVENTS = List.of(
         new Event("Аирдроп", null, every(9, 0, 2, 9)),
         new Event("Состязание", null, every(7, 45, 3, 7)),
         new Event("Тёмная башня", null, times("15:30", "20:30")),
         new Event("Таинственная бочка", null, times("12:00", "16:00", "21:30", "00:00")),
         new Event("Подпольный рынок", null, times("10:00", "14:00", "18:30", "22:00")),
         new Event("Захват талисмана", null, times("19:30")),
         new Event("Битва с боссом",
               EnumSet.of(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY), times("17:30")),
         new Event("Защита особняка", EnumSet.of(DayOfWeek.SATURDAY), times("17:30"))
   );

   private RwEventSchedule() {
   }

   /** {@code count} starts, {@code stepHours} apart, beginning at hour:minute (09:00 every 2h x9 = 09..01). */
   private static List<LocalTime> every(int hour, int minute, int stepHours, int count) {
      List<LocalTime> list = new ArrayList<>();
      for (int i = 0; i < count; i++) {
         list.add(LocalTime.of((hour + i * stepHours) % 24, minute));
      }
      return list;
   }

   private static List<LocalTime> times(String... values) {
      List<LocalTime> list = new ArrayList<>();
      for (String value : values) list.add(LocalTime.parse(value));
      return list;
   }

   /** Every event with its next (or currently running) start, soonest first. */
   public static List<Next> upcoming() {
      ZonedDateTime now = ZonedDateTime.now(MSK);
      List<Next> result = new ArrayList<>();
      for (Event event : EVENTS) {
         ZonedDateTime best = null;
         for (int dayOffset = -1; dayOffset <= 7 && best == null; dayOffset++) {
            ZonedDateTime day = now.plusDays(dayOffset);
            if (event.days() != null && !event.days().contains(day.getDayOfWeek())) continue;
            List<LocalTime> sorted = new ArrayList<>(event.times());
            sorted.sort(Comparator.naturalOrder());
            for (LocalTime time : sorted) {
               ZonedDateTime start = day.with(time).withSecond(0).withNano(0);
               if (!start.plus(RUNNING).isBefore(now)) {
                  best = start;
                  break;
               }
            }
         }
         if (best == null) continue;
         boolean running = !best.isAfter(now);
         long left = running ? 0L : Duration.between(now, best).getSeconds();
         result.add(new Next(event.name(), best.withZoneSameInstant(ZoneId.systemDefault()), running, left));
      }
      result.sort(Comparator.comparing(Next::startLocal));
      return result;
   }

   /** "18:30" today, otherwise with the weekday ("Пт 17:30"), in the PC's time zone. */
   public static String formatStart(ZonedDateTime startLocal) {
      String time = String.format("%02d:%02d", startLocal.getHour(), startLocal.getMinute());
      if (startLocal.toLocalDate().equals(ZonedDateTime.now(ZoneId.systemDefault()).toLocalDate())) return time;
      String day = startLocal.getDayOfWeek().getDisplayName(TextStyle.SHORT, Locale.forLanguageTag("ru"));
      return Character.toUpperCase(day.charAt(0)) + day.substring(1) + " " + time;
   }

   /** "12:34" under an hour, otherwise "3ч 05м". */
   public static String formatCountdown(long seconds) {
      if (seconds < 3600) return (seconds / 60) + ":" + String.format("%02d", seconds % 60);
      long hours = seconds / 3600;
      long minutes = (seconds % 3600) / 60;
      return hours + "ч " + String.format("%02d", minutes) + "м";
   }
}
