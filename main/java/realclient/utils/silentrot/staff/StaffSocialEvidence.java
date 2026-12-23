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
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import realclient.utils.silentrot.staff.StaffVisibilityTracker.Finding;

public final class StaffSocialEvidence {

    private final Map<String, Recent> recent;

    private Set<UUID> seen;

    private final Map<String, Long> pending = new HashMap<>();

    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9_]{3,16}");

    private final Map<String, Long> lastVisible;

    private boolean socialInitialized;

    public StaffSocialEvidence() {
        this.recent = new LinkedHashMap<>();
        this.seen = new HashSet<>();
        this.lastVisible = new HashMap<>();
    }

    public List<Finding> update(Collection<Contact> contacts, Set<UUID> uUIDs, Set<String> set, UUID uUID, long var5) {
        HashSet set2 = new HashSet();
        for (String var9 : set) {
            String var10 = var9.toLowerCase(Locale.ROOT);
            set2.add(var10);
            this.lastVisible.put(var10, var5);
        }
        this.lastVisible.values().removeIf(var2x -> var5 - var2x >= 10000L);
        HashSet set3 = new HashSet();
        ArrayList list = new ArrayList();
        for (Contact contact : contacts) {
            if (eligible(contact, uUIDs, set2, uUID) && 
                (!contact.source()
                .equals("Team") || 
                this.lastVisible.containsKey(contact.name()
                .toLowerCase(Locale.ROOT)))) {
                String var12 = StaffNameRegistry.role(contact.name(), contact.role());
                if (!var12.isEmpty()) {
                    String var13 = key(contact);
                    set3.add(var13);
                    if (var5 - this.pending.computeIfAbsent(var13, var2x -> var5) >= 1000L) {
                        list.add(finding(contact));
                    }
                }
            }
        }
        this.pending.keySet().retainAll(set3);
        this.recent.values().removeIf(recent -> var5 - recent.time() >= 10000L || !eligible(recent.contact(), uUIDs, set2, uUID));
        for (Recent recent2 : this.recent.values()) {
            list.add(finding(recent2.contact()));
        }
        return List.copyOf(list);
    }

    private static Finding finding(Contact contact) {
        return new Finding(
            contact.id(), 
            contact.name(), 
            StaffNameRegistry.role(contact.name(), contact.role()), 
            contact.source(), 
            contact.source());
    }

    private static boolean valid(Contact contact) {
        return contact.id() != null && contact.name() != null && NAME.matcher(contact.name()).matches();
    }

    public void observeChat(Contact contact, long time) {
        this.observeRecent(new Contact(contact.id(), contact.name(), contact.role(), "Chat"), time);
    }

    private static String key(Contact contact) {
        return contact.source() + ":" + contact.id();
    }

    public void observeSocial(Collection<Contact> contacts, Set<UUID> uUIDs, long time) {
        HashSet<UUID> seen = new HashSet();
        for (Contact contact : contacts) {
            if (valid(contact)) {
                seen.add(contact.id());
                if (this.socialInitialized && !this.seen.contains(contact.id()) && !uUIDs.contains(contact.id())) {
                    this.observeRecent(new Contact(contact.id(), contact.name(), contact.role(), "P"), time);
                }
            }
        }
        this.seen = seen;
        this.socialInitialized = true;
    }

    public void clear() {
        this.pending.clear();
        this.recent.clear();
        this.seen.clear();
        this.lastVisible.clear();
        this.socialInitialized = false;
    }

    private static boolean eligible(Contact contact, Set<UUID> uUIDs, Set<String> set, UUID uUID) {
        return valid(contact) && 
            !contact.id()
            .equals(uUID) && 
            !uUIDs.contains(contact.id()) && 
            !set.contains(contact.name()
            .toLowerCase(Locale.ROOT));
    }

    private void observeRecent(Contact contact, long time) {
        if (valid(contact) && !StaffNameRegistry.role(contact.name(), contact.role()).isEmpty()) {
            this.recent.put(key(contact), new Recent(contact, time));
            while (this.recent.size() > 256) {
                this.recent.remove(this.recent.keySet().iterator().next());
            }
        }
    }

    public static List<Finding> merge(List<Finding> findings, List<Finding> findings2) {
        ArrayList<Finding> findings3 = new ArrayList(findings);
        findings2.stream().sorted(Comparator.comparingInt(finding -> {
            String var1x = finding.source();
            return switch(var1x) {
                case "Group" ->
                    0;
                case "Voice" ->
                    1;
                case "Chat" ->
                    2;
                case "Team" ->
                    3;
                default ->
                    4;
            };
        })).forEach(findings3::add);
        HashSet set = new HashSet();
        HashSet set2 = new HashSet();
        ArrayList list = new ArrayList();
        for (Finding finding2 : findings3) {
            String var8 = finding2.name().toLowerCase(Locale.ROOT);
            if (!set.contains(finding2.id()) && !set2.contains(var8)) {
                set.add(finding2.id());
                set2.add(var8);
                list.add(finding2);
                if (list.size() == 32) {
                    break;
                }
            }
        }
        return list.stream().sorted(Comparator.comparing(Finding::name, String.CASE_INSENSITIVE_ORDER)).toList();
    }

    public record Contact(UUID id, String name, String role, String source) {
    }

    record Recent(Contact contact, long time) {
    }
}
