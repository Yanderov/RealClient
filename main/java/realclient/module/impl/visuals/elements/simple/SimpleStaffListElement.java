package realclient.module.impl.visuals.elements.simple;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraft.scoreboard.Team;
import net.minecraft.world.GameMode;
import realclient.module.api.Category;
import realclient.renderengine.render.RenderFrameMetrics;
import realclient.utils.render.ColorUtil;
import realclient.utils.staff.StaffStorage;

/** Staff list: detection from dimasik (team prefix rank, spectators, vanished known staff), Keybinds look. */
@Environment(EnvType.CLIENT)
public class SimpleStaffListElement extends PillListElement {
    private static final Pattern NAME_PATTERN = Pattern.compile("^\\w{3,16}$");
    private static final Pattern STAFF_PREFIX = Pattern.compile(
            ".*(owner|admin|moder|helper|curator|support|staff|куратор|модер|админ|хелпер|поддержка|сотрудник|стаж[её]р).*",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    private static final int ONLINE_COLOR = ColorUtil.getColor(134, 255, 174);
    private static final int SPEC_COLOR = ColorUtil.getColor(255, 190, 80);
    private static final int VANISH_COLOR = ColorUtil.getColor(255, 95, 95);

    private enum State { ONLINE, SPECTATOR, VANISH }

    private record StaffInfo(String nick, String prefix, State state, int rank) {
    }

    private final List<Row> cachedRows = new ArrayList<>();
    private long collectedFrameId = Long.MIN_VALUE;

    public SimpleStaffListElement() {
        super("Staff List", 10f, 400f);
    }

    @Override
    protected String title() {
        return "Staff";
    }

    @Override
    protected String headerIcon() {
        return Category.PLAYER.getIcon();
    }

    @Override
    protected List<Row> rows() {
        long frameId = RenderFrameMetrics.getInstance().frameId();
        if (frameId != 0L && frameId == collectedFrameId) return cachedRows;
        collectedFrameId = frameId;
        cachedRows.clear();
        Set<String> shown = new HashSet<>();
        realclient.module.impl.misc.StaffCheckerRW checker = realclient.module.impl.misc.StaffCheckerRW.getEnabled();
        if (checker != null) {
            // StaffCheckerRW (Silent): стафф из таба/команд/сущностей/чата; обычное определение ниже дополняет список
            for (realclient.utils.silentrot.staff.StaffListTracker.Entry entry : checker.entries()) {
                String label = entry.statusLabel();
                int color = "Vanish".equals(label) ? VANISH_COLOR : "Spec".equals(label) ? SPEC_COLOR : ONLINE_COLOR;
                String rank = entry.rank() == null || entry.rank().isBlank() ? "" : entry.rank() + " ";
                if (shown.add(entry.name().toLowerCase(Locale.ROOT))) {
                    cachedRows.add(new Row(entry.name(), Category.PLAYER.getIcon(), rank + entry.name(), label, color));
                }
            }
        }
        for (StaffInfo info : collectStaff()) {
            if (!shown.add(info.nick().toLowerCase(Locale.ROOT))) continue;
            String prefix = info.prefix().trim();
            String name = prefix.isEmpty() ? info.nick() : prefix + " " + info.nick();
            cachedRows.add(new Row(info.nick(), Category.PLAYER.getIcon(), name, stateText(info.state()), stateColor(info.state())));
        }
        return cachedRows;
    }

    /** Staff rank from the team prefix (dimasik StaffList): higher = more important, -1 = not staff. */
    private static int rankOf(String prefix) {
        String p = prefix == null ? "" : prefix.toLowerCase(Locale.ROOT);
        if (!STAFF_PREFIX.matcher(p).matches()) return -1;
        if (p.contains("owner")) return 10;
        if (p.contains("admin") || p.contains("админ")) return 9;
        if (p.contains("curator") || p.contains("куратор")) return 8;
        if (p.contains("moder") || p.contains("модер")) return 7;
        if (p.contains("helper") || p.contains("хелпер")) return 6;
        if (p.contains("support") || p.contains("поддержка")) return 5;
        if (p.contains("staff") || p.contains("сотрудник")) return 4;
        return 3;
    }

    /** Same detection as dimasik: staff comes from the team PREFIX (not the nickname) plus the saved staff list. */
    private static List<StaffInfo> collectStaff() {
        MinecraftClient mc = MinecraftClient.getInstance();
        Map<String, StaffInfo> byName = new LinkedHashMap<>();
        if (mc.world == null || mc.player == null || mc.getNetworkHandler() == null) return new ArrayList<>();
        Scoreboard scoreboard = mc.world.getScoreboard();

        Set<String> online = new HashSet<>();
        for (PlayerListEntry e : mc.getNetworkHandler().getPlayerList()) {
            online.add(e.getProfile().name().toLowerCase(Locale.ROOT));
        }

        // vanished: known staff that are not on the tab list any more
        for (String nick : StaffStorage.getStaff()) {
            if (!NAME_PATTERN.matcher(nick).matches() || online.contains(nick.toLowerCase(Locale.ROOT))) continue;
            Team team = scoreboard.getScoreHolderTeam(nick);
            String prefix = team != null ? team.getPrefix().getString() : "";
            byName.put(nick, new StaffInfo(nick, prefix, State.VANISH, Math.max(0, rankOf(prefix))));
        }

        // spectators that sit in a team
        for (PlayerListEntry e : mc.getNetworkHandler().getPlayerList()) {
            String nick = e.getProfile().name();
            Team team = scoreboard.getScoreHolderTeam(nick);
            if (team != null && e.getGameMode() == GameMode.SPECTATOR) {
                String prefix = team.getPrefix().getString();
                byName.put(nick, new StaffInfo(nick, prefix, State.SPECTATOR, Math.max(0, rankOf(prefix))));
            }
        }

        // online staff: team prefix looks like a staff rank (or the nick is in the saved staff list)
        for (Team team : scoreboard.getTeams()) {
            String prefix = team.getPrefix().getString();
            int teamRank = rankOf(prefix);
            for (String member : team.getPlayerList()) {
                if (!online.contains(member.toLowerCase(Locale.ROOT)) || byName.containsKey(member)) continue;
                boolean saved = StaffStorage.isStaff(member);
                if (!saved && (teamRank < 0 || !NAME_PATTERN.matcher(member).matches())) continue;
                byName.put(member, new StaffInfo(member, prefix, State.ONLINE, Math.max(0, teamRank)));
            }
        }

        List<StaffInfo> list = new ArrayList<>(byName.values());
        list.sort(Comparator.comparingInt((StaffInfo info) -> stateOrder(info.state()))
                .thenComparingInt(info -> -info.rank())
                .thenComparing(info -> info.nick().toLowerCase(Locale.ROOT)));
        return list;
    }

    private static int stateOrder(State s) {
        return switch (s) {
            case ONLINE -> 0;
            case SPECTATOR -> 1;
            case VANISH -> 2;
        };
    }

    private static String stateText(State s) {
        return switch (s) {
            case ONLINE -> "Active";
            case SPECTATOR -> "GM3";
            case VANISH -> "Vanish";
        };
    }

    private static int stateColor(State s) {
        return switch (s) {
            case ONLINE -> ONLINE_COLOR;
            case SPECTATOR -> SPEC_COLOR;
            case VANISH -> VANISH_COLOR;
        };
    }
}
