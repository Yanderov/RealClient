package realclient.module.impl.visuals.elements.simple;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import realclient.module.api.Category;
import realclient.utils.render.ColorUtil;
import realclient.utils.rwevent.EventTracker;
import realclient.utils.rwevent.RwEventSchedule;
import realclient.utils.waypoint.EventWaypointStorage;
import realclient.utils.waypoint.WaypointManager;

/**
 * ReallyWorld events, always visible: the fixed RW schedule (Moscow time) converted to the PC's time zone with a
 * countdown, plus events announced in chat that are not on the schedule. Same look as Keybinds.
 */
@Environment(EnvType.CLIENT)
public class SimpleEventsElement extends PillListElement {
    private static final int RUNNING_COLOR = ColorUtil.getColor(134, 255, 174);
    private static final long ROW_REFRESH_MS = 1_000L;
    private long rowsRefreshAt;
    private List<Row> cachedRows = List.of();

    public SimpleEventsElement() {
        super("Events", 10f, 320f);
    }

    @Override
    protected String title() {
        return "Events";
    }

    @Override
    protected String headerIcon() {
        return Category.MISC.getIcon();
    }

    @Override
    protected List<Row> rows() {
        long now = System.currentTimeMillis();
        if (now < rowsRefreshAt) return cachedRows;

        List<Row> rows = newRows();
        Set<String> scheduled = new HashSet<>();
        for (RwEventSchedule.Next next : RwEventSchedule.upcoming()) {
            scheduled.add(next.name().toLowerCase(Locale.ROOT));
            String value = next.running()
                    ? "идёт"
                    : RwEventSchedule.formatStart(next.startLocal()) + "  " + RwEventSchedule.formatCountdown(next.secondsLeft());
            rows.add(new Row(next.name(), Category.MISC.getIcon(), next.name(), value, next.running() ? RUNNING_COLOR : 0));
        }
        // events only announced in chat (not on the fixed schedule)
        for (EventTracker.Entry entry : EventTracker.entries()) {
            if (scheduled.contains(entry.name().toLowerCase(Locale.ROOT))) continue;
            long left = entry.secondsUntilStart();
            String value = left > 0
                    ? entry.localTime() + "  " + RwEventSchedule.formatCountdown(left)
                    : entry.localTime();
            rows.add(new Row("chat:" + entry.name(), Category.MISC.getIcon(), entry.name(), value, left > 0 ? 0 : RUNNING_COLOR));
        }
        // Event markers (auto-added from chat announcements) belong here too, even after the
        // tracker entry itself expires (the marker lingers through its grace period).
        Set<String> listed = new HashSet<>();
        for (Row row : rows) listed.add(row.name().toLowerCase(Locale.ROOT));
        for (EventWaypointStorage.Entry entry : EventWaypointStorage.getInstance().getWaypoints().values()) {
            if (!listed.add(entry.getName().toLowerCase(Locale.ROOT))) continue;
            String coords = entry.getX() + " " + entry.getY() + " " + entry.getZ();
            rows.add(new Row("event:" + entry.getName(), Category.MISC.getIcon(), entry.getName(), coords, RUNNING_COLOR));
        }
        // Manual waypoints (.waypoint add / coords) belong in the same list.
        for (var waypoint : WaypointManager.getInstance().getWaypoints()) {
            String coords = (int) Math.floor(waypoint.x) + " " + (int) Math.floor(waypoint.y) + " " + (int) Math.floor(waypoint.z);
            rows.add(new Row("wp:" + waypoint.name, Category.MISC.getIcon(), waypoint.name, coords, 0));
        }
        cachedRows = List.copyOf(rows);
        rowsRefreshAt = now + ROW_REFRESH_MS;
        return cachedRows;
    }
}
