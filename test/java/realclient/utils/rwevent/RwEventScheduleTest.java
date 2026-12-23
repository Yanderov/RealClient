package realclient.utils.rwevent;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class RwEventScheduleTest {
    @Test
    void everyEventHasANextStart() {
        List<RwEventSchedule.Next> next = RwEventSchedule.upcoming();
        assertEquals(8, next.size());
        for (int i = 1; i < next.size(); i++) {
            assertTrue(!next.get(i).startLocal().isBefore(next.get(i - 1).startLocal()), "sorted by start");
        }
        for (RwEventSchedule.Next event : next) {
            assertTrue(event.running() || event.secondsLeft() > 0);
            assertTrue(event.secondsLeft() <= 8L * 24 * 3600, "within a week");
        }
    }

    @Test
    void countdownFormatting() {
        assertEquals("4:05", RwEventSchedule.formatCountdown(245));
        assertEquals("2ч 05м", RwEventSchedule.formatCountdown(2 * 3600 + 5 * 60 + 30));
    }
}
