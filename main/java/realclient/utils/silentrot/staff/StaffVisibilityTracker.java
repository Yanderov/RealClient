package realclient.utils.silentrot.staff;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

public final class StaffVisibilityTracker {

    private final Map<UUID, String> roles = new LinkedHashMap<>();

    private final Map<UUID, Long> firstHidden = new HashMap<>();

    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9_]{3,16}");

    public List<Finding> update(Collection<Player> players, UUID uUID, long var3) {
        LinkedHashMap<UUID, Player> map = new LinkedHashMap();
        for (Player player : players) {
            if (player.id() != null && !player.id().equals(uUID) && player.name() != null && NAME.matcher(player.name()).matches()) {
                Player player2 = (Player) map.get(player.id());
                if (player2 == null) {
                    map.put(player.id(), player);
                } else {
                    map.put(player.id(), new Player(
                        player.id(), 
                        player.name(), 
                        !player.role()
                        .isEmpty() ? player.role() : player2.role(), 
                        player.listed() || 
                        player2.listed(), 
                        player.spectator() || 
                        player2.spectator(), 
                        player.profile() || 
                        player2.profile(), 
                        player.entity() || 
                        player2.entity()));
                }
            }
        }
        HashSet<UUID> uUIDs = new HashSet();
        HashSet<String> set = new HashSet();
        for (Player player3 : map.values()) {
            if (player3.listed()) {
                set.add(player3.name().toLowerCase(Locale.ROOT));
            }
        }
        ArrayList<Finding> findings = new ArrayList();
        for (Player player4 : map.values()) {
            if (!player4.role().isEmpty()) {
                this.roles.put(player4.id(), player4.role());
            }
            String role = StaffNameRegistry.role(player4.name(), this.roles.getOrDefault(player4.id(), ""));
            if (!role.isEmpty() && 
                !player4.listed() && 
                !set.contains(player4.name()
                .toLowerCase(Locale.ROOT)) && 
                (player4.spectator() || 
                player4.entity())) {
                uUIDs.add(player4.id());
                long var12 = this.firstHidden.computeIfAbsent(player4.id(), uUID2 -> var3);
                if (var3 - var12 >= 1000L) {
                    findings.add(new Finding(
                        player4.id(), 
                        player4.name(), 
                        role, 
                        player4.spectator() ? "Spec" : "Near", 
                        player4.profile() ? "PlayerInfo" : "Entity"));
                }
            }
        }
        this.firstHidden.keySet().retainAll(uUIDs);
        while (this.roles.size() > 512) {
            this.roles.remove(this.roles.keySet().iterator().next());
        }
        return findings.stream().sorted(Comparator.comparing(Finding::name, String.CASE_INSENSITIVE_ORDER)).limit(32L).toList();
    }

    public void clear() {
        this.roles.clear();
        this.firstHidden.clear();
    }

    public record Finding(UUID id, String name, String role, String status, String source) {
    }

    public record Player(UUID id, String name, String role, boolean listed, boolean spectator, boolean profile, boolean entity) {

        public Player(UUID uUID, String name, String role, boolean listed, boolean spectator, boolean profile) {
            this(uUID, name, role, listed, spectator, profile, !profile);
        }
    }
}
