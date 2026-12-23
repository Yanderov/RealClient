package realclient.utils.silentrot.staff;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import realclient.utils.silentrot.staff.StaffPacketCapture.Observation;
import realclient.utils.silentrot.staff.StaffVisibilityTracker.Finding;

public final class StaffPacketEvidence {

    private final Map<String, Stamp> recent;

    private long suppressUntil;

    private final long started;

    private long batchStarted;

    private final Map<String, Match> diagnosticMatches;

    private final Set<String> batchNames;

    private long bulkIgnored;

    private final Map<String, Long> counts = new LinkedHashMap<>();

    public List<Finding> findings(Set<String> set, String var2, long var3) {
        this.expire(var3);
        HashSet set2 = new HashSet();
        for (String var7 : set) {
            set2.add(var7.toLowerCase(Locale.ROOT));
        }
        this.recent.values().removeIf(stamp -> set2.contains(stamp.name().toLowerCase(Locale.ROOT)) || stamp.name().equalsIgnoreCase(var2));
        if (var3 < this.suppressUntil) {
            return List.of();
        } else {
            LinkedHashMap<String, Set<String>> map = new LinkedHashMap<>();
            HashMap<String, String> map2 = new HashMap<>();
            for (Stamp stamp2 : this.recent.values()) {
                if (Set.of("Plugin", "Score", "Sender").contains(stamp2.source())) {
                    String var10 = stamp2.name().toLowerCase(Locale.ROOT);
                    if (!var10.equalsIgnoreCase(var2) && !set2.contains(var10)) {
                        map.computeIfAbsent(var10, var0 -> new HashSet<>()).add(stamp2.source());
                        map2.put(var10, stamp2.name());
                    }
                }
            }
            ArrayList list = new ArrayList();
            for (Entry<String, Set<String>> entry : map.entrySet()) {
                if (((Set) entry.getValue()).size() >= 2) {
                    String name = (String) map2.get(entry.getKey());
                    list.add(new Finding(
                        UUID.nameUUIDFromBytes(("OfflinePlayer:" + name).getBytes(StandardCharsets.UTF_8)), 
                        name, 
                        "Staff", 
                        "Signal", 
                        String.join("+", new TreeSet<>((Collection<? extends CharSequence>) entry.getValue()))));
                }
            }
            return list.stream().sorted(Comparator.comparing(Finding::name, String.CASE_INSENSITIVE_ORDER)).limit(32L).toList();
        }
    }

    public Map<String, Object> report(long var1) {
        this.expire(var1);
        this.diagnosticMatches.values().removeIf(match -> var1 - match.time() >= 120000L);
        LinkedHashMap<String, Object> map = new LinkedHashMap();
        map.put("sessionAgeSeconds", Math.max(0L, var1 - this.started) / 1000L);
        map.put("warmupSeconds", 10);
        map.put("packetCounts", new LinkedHashMap<>(this.counts));
        map.put("bulkDirectoryPacketsIgnored", this.bulkIgnored);
        map.put("recentNicknameSignals", List.copyOf(this.recent.values()));
        map.put("diagnosticNicknameMatchesLast120Seconds", List.copyOf(this.diagnosticMatches.values()));
        map.put("meaning", "Nickname coincidences do not confirm online or spectator state. No raw payload or chat text is saved.");
        return map;
    }

    public void observe(Observation observation) {
        String channel = observation.source() + ":" + observation.channel().substring(0, Math.min(128, observation.channel().length()));
        if (this.counts.containsKey(channel) || this.counts.size() < 128) {
            this.counts.merge(channel, 1L, Long::sum);
        }
        for (String name : observation.names()) {
            if (StaffNameRegistry.contains(name)) {
                String var5 = channel + ":" + name.toLowerCase(Locale.ROOT);
                this.diagnosticMatches.remove(var5);
                this.diagnosticMatches.put(var5, new Match(name, observation.source(), channel, observation.time()));
            }
        }
        while (this.diagnosticMatches.size() > 512) {
            this.diagnosticMatches.remove(this.diagnosticMatches.keySet().iterator().next());
        }
        if (observation.time() - this.batchStarted >= 1000L) {
            this.batchStarted = observation.time();
            this.batchNames.clear();
        }
        for (String var8 : observation.names()) {
            if (StaffNameRegistry.contains(var8)) {
                this.batchNames.add(var8.toLowerCase(Locale.ROOT));
            }
        }
        if (this.batchNames.size() >= 8) {
            this.bulkIgnored++;
            this.recent.clear();
            this.suppressUntil = observation.time() + 10000L;
        } else if (observation.names().size() >= 8) {
            this.bulkIgnored++;
        } else if (observation.time() - this.started >= 10000L && observation.time() >= this.suppressUntil) {
            for (String name2 : observation.names()) {
                if (StaffNameRegistry.contains(name2)) {
                    this.recent.put(name2.toLowerCase(Locale.ROOT) + ":" + observation.source(), new Stamp(name2, observation.source(), observation.time()));
                }
            }
            while (this.recent.size() > 512) {
                this.recent.remove(this.recent.keySet().iterator().next());
            }
        }
    }

    public StaffPacketEvidence(long started) {
        this.recent = new LinkedHashMap<>();
        this.diagnosticMatches = new LinkedHashMap<>();
        this.batchNames = new HashSet<>();
        this.started = started;
    }

    private void expire(long var1) {
        this.recent.values().removeIf(stamp -> var1 - stamp.time() >= 10000L);
    }

    record Match(String name, String source, String channel, long time) {
    }

    record Stamp(String name, String source, long time) {
    }
}
