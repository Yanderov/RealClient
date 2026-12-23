package realclient.utils.silentrot.staff;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class StaffListTracker {

    private static final Pattern NICK = Pattern.compile("(?<![A-Za-z0-9_])[A-Za-z0-9_]{3,16}(?![A-Za-z0-9_])");

    private final Predicate<String> known;

    private static final long CHAT_TTL_MS = 120000L;

    private static final Pattern LAST_LABEL = Pattern.compile("(\\[[^\\[\\]]{2,24}\\]|[^\\s\\[\\]]+)\\s*$");

    private final Map<String, ChatHit> chat = new LinkedHashMap<>();

    private List<realclient.utils.silentrot.staff.StaffListTracker.Entry> entries = List.of();

    public List<realclient.utils.silentrot.staff.StaffListTracker.Entry> entries() {
        return this.entries;
    }

    private boolean staff(String var1, String var2, boolean var3, boolean var4) {
        return this.known.test(var1) || (!var4 || var3) && (StaffNameParser.isStaff(var2) || var3);
    }

    public void observeChat(String var1, String name, boolean var3, long time) {
        if (var1 != null) {
            String var6 = StaffNameParser.plain(var1);
            Matcher matcher = NICK.matcher(var6);
            boolean var8 = false;
            while (matcher.find()) {
                String name2 = matcher.group();
                boolean var10 = name != null && name.equalsIgnoreCase(name2);
                String values = var6.substring(0, matcher.start());
                String rank = null;
                if (var10) {
                    rank = StaffNameParser.rank(values);
                } else if (name == null) {
                    Matcher matcher2 = LAST_LABEL.matcher(values);
                    if (matcher2.find()) {
                        rank = StaffNameParser.rank(matcher2.group(1));
                    }
                }
                if (this.known.test(name2) || var10 && this.staff(name2, rank, values.contains("★"), var3)) {
                    this.remember(name2, rank, time);
                    var8 |= var10;
                }
            }
            if (!var8 && StaffNameParser.validName(name) && this.known.test(name)) {
                this.remember(name, null, time);
            }
        }
    }

    private void remember(String name, String rank, long time) {
        String var5 = key(name);
        this.chat.remove(var5);
        this.chat.put(var5, new ChatHit(name, rank, time));
        while (this.chat.size() > 512) {
            this.chat.remove(this.chat.keySet().iterator().next());
        }
    }

    private static String key(String var0) {
        return var0.toLowerCase(Locale.ROOT);
    }

    public StaffListTracker(Predicate<String> known) {
        this.known = known;
    }

    public void clear() {
        this.chat.clear();
        this.entries = List.of();
    }

    public StaffListTracker() {
        this(DefaultStaffNames::contains);
    }

    public List<realclient.utils.silentrot.staff.StaffListTracker.Entry> update(
        Collection<Player> players, 
        Collection<Team> teams, 
        Collection<Entity> entities, 
        String var4, 
        boolean var5, 
        long var6) {
        LinkedHashMap<String, Found> map = new LinkedHashMap();
        for (Player player : players) {
            if (StaffNameParser.validName(player.name())) {
                String var11 = player.display() == null ? "" : player.display();
                String values = StaffNameParser.plain(var11).trim().equalsIgnoreCase(player.name()) ? "" : var11;
                String var13 = StaffNameParser.rank(values, player.team(), player.scoreboardTeam());
                boolean var14 = var11.contains("★") || 
                    player.team() != null && 
                    player.team()
                    .contains("★") || 
                    player.scoreboardTeam() != null && 
                    player.scoreboardTeam()
                    .contains("★");
                if (this.staff(player.name(), var13, var14, var5)) {
                    Found found = map.computeIfAbsent(key(player.name()), var1x -> new Found(player.name()));
                    found.rank = StaffNameParser.prefer(found.rank, var13);
                    found.sources.add(Source.TAB);
                    found.status = player.spectator() ? Status.SPECTATOR : (player.listed() ? Status.ONLINE : Status.VANISH);
                }
            }
        }
        for (Team team : teams) {
            String var24 = StaffNameParser.rank(team.label());
            boolean var28 = team.label() != null && team.label().contains("★");
            for (String name : team.names()) {
                if (StaffNameParser.validName(name)) {
                    Found found2 = (Found) map.get(key(name));
                    if (found2 == null) {
                        if (!this.staff(name, var24, var28, var5)) {
                            continue;
                        }
                        found2 = new Found(name);
                        map.put(key(name), found2);
                    }
                    found2.rank = StaffNameParser.prefer(found2.rank, var24);
                    found2.sources.add(Source.TEAM);
                }
            }
        }
        for (Entity entity : entities) {
            if (StaffNameParser.validName(entity.name())) {
                Found found3 = (Found) map.get(key(entity.name()));
                if (found3 == null) {
                    String rank = StaffNameParser.rank(entity.team());
                    boolean var31 = entity.team() != null && entity.team().contains("★");
                    if (!this.staff(entity.name(), rank, var31, var5)) {
                        continue;
                    }
                    found3 = new Found(entity.name());
                    found3.rank = rank;
                    map.put(key(entity.name()), found3);
                }
                found3.sources.add(Source.ENTITY);
                if (!entity.spectator() && found3.status != Status.SPECTATOR) {
                    found3.status = Status.NEAR;
                } else {
                    found3.status = Status.SPECTATOR;
                }
                found3.distance = entity.distance();
            }
        }
        this.chat.values().removeIf(chatHit -> var6 - chatHit.time() > 120000L);
        for (java.util.Map.Entry entry : this.chat.entrySet()) {
            Found found4 = (Found) map.get(entry.getKey());
            if (found4 == null) {
                found4 = new Found(((ChatHit) entry.getValue()).name());
                found4.status = Status.CHAT;
                found4.chatSeconds = (int) (Math.max(0L, var6 - ((ChatHit) entry.getValue()).time()) / 1000L);
                map.put((String) entry.getKey(), found4);
            }
            found4.rank = StaffNameParser.prefer(found4.rank, ((ChatHit) entry.getValue()).rank());
            found4.sources.add(Source.CHAT);
        }
        if (var4 != null) {
            map.remove(key(var4));
        }
        ArrayList<realclient.utils.silentrot.staff.StaffListTracker.Entry> entries = new ArrayList(map.size());
        for (Found found5 : map.values()) {
            entries.add(found5.freeze());
        }
        entries.sort(Comparator.comparing(realclient.utils.silentrot.staff.StaffListTracker.Entry::status)
            .thenComparing(realclient.utils.silentrot.staff.StaffListTracker.Entry::name, String.CASE_INSENSITIVE_ORDER));
        this.entries = List.copyOf(entries);
        return this.entries;
    }

    record ChatHit(String name, String rank, long time) {
    }

    public record Entity(String name, String team, boolean spectator, float distance) {
    }

    public record Entry(String name, String rank, Status status, float distance, int chatSeconds, Set<Source> sources) {

        public String statusLabel() {
            return switch (this.status) {
                case SPECTATOR -> "Spec";
                case NEAR -> Math.round(this.distance) + "m";
                case ONLINE -> "Online";
                case VANISH -> "Vanish";
                case CHAT -> "Chat " + this.chatSeconds + "s";
            };
        }
    }

    static final class Found {

        String rank;

        Status status = Status.VANISH;

        final String name;

        int chatSeconds;

        float distance;

        final EnumSet<Source> sources = EnumSet.noneOf(Source.class);

        realclient.utils.silentrot.staff.StaffListTracker.Entry freeze() {
            return new realclient.utils.silentrot.staff.StaffListTracker.Entry(
                this.name, 
                this.rank == null ? "Staff" : this.rank, 
                this.status, 
                this.distance, 
                this.chatSeconds, 
                Set.copyOf(this.sources));
        }

        Found(String name) {
            this.name = name;
        }
    }

    public record Player(String name, String display, String team, String scoreboardTeam, boolean listed, boolean spectator) {

        public Player(String name, String display, String team, boolean listed, boolean spectator) {
            this(name, display, team, "", listed, spectator);
        }
    }

    public static enum Source {

        TAB, TEAM, ENTITY, CHAT
    }

    public static enum Status {

        SPECTATOR, NEAR, ONLINE, VANISH, CHAT
    }

    public record Team(String label, Collection<String> names) {
    }
}
