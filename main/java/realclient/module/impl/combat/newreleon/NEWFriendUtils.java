package realclient.module.impl.combat.newreleon;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;

public final class NEWFriendUtils {
    private static final Gson GSON = new Gson();
    private static final Path FILE = FabricLoader.getInstance().getGameDir()
            .resolve("newreleon").resolve("friends.json");
    private static final List<NEWFriend> FRIENDS = new ArrayList<>();

    private NEWFriendUtils() {
    }

    public static void load() {
        if (!Files.isRegularFile(FILE)) return;
        try (Reader reader = Files.newBufferedReader(FILE)) {
            List<String> names = GSON.fromJson(reader, new TypeToken<List<String>>() {}.getType());
            setFriends(names);
        } catch (Exception ignored) {
        }
    }

    public static void save() {
        try {
            Files.createDirectories(FILE.getParent());
            try (Writer writer = Files.newBufferedWriter(FILE)) {
                GSON.toJson(getFriendNames(), writer);
            }
        } catch (Exception ignored) {
        }
    }

    public static void addFriend(PlayerEntity player) { if (player != null) addFriend(player.getName().getString()); }
    public static boolean isFriend(Entity entity) { return entity instanceof PlayerEntity player && isFriend(player.getName().getString()); }
    public static boolean isFriend(String name) {
        // The stream lambda spins NEWFriend on first use: if that class file cannot be read
        // (e.g. the jar was replaced under the running game), the bootstrap fails on EVERY
        // call and took the whole aura target filter down with it. Friends check must never
        // be able to brick target selection.
        try {
            String normalized = normalizeName(name);
            return !normalized.isEmpty() && FRIENDS.stream().anyMatch(friend -> friend.name.equalsIgnoreCase(normalized));
        } catch (Throwable ignored) {
            return false;
        }
    }
    public static void addFriend(String name) { String normalized=normalizeName(name); if(!normalized.isEmpty()&&!isFriend(normalized))FRIENDS.add(new NEWFriend(normalized)); }
    public static void addFriendAndSave(String name) { addFriend(name); save(); }
    public static void removeFriend(PlayerEntity player) { if(player!=null)removeFriend(player.getName().getString()); }
    public static void removeFriend(String name) { String normalized=normalizeName(name); FRIENDS.removeIf(friend->friend.name.equalsIgnoreCase(normalized)); }
    public static void removeFriendAndSave(String name) { removeFriend(name); save(); }
    public static void clear() { FRIENDS.clear(); }
    public static void clearAndSave() { clear(); save(); }
    public static List<NEWFriend> getFriends() { return FRIENDS; }
    public static List<String> getFriendNames() { return FRIENDS.stream().map(NEWFriend::getName).collect(Collectors.toList()); }
    public static int size() { return FRIENDS.size(); }
    public static void setFriends(List<String> names) { FRIENDS.clear(); Set<String> unique=new LinkedHashSet<>(); if(names!=null)for(String name:names){String normalized=normalizeName(name);if(!normalized.isEmpty())unique.add(normalized);}for(String name:unique)FRIENDS.add(new NEWFriend(name)); }
    public static Set<String> friends() { return new LinkedHashSet<>(getFriendNames()); }
    public static String normalizeName(String value) { if(value==null)return "";String cleaned=value.replaceAll("\\p{Cf}","").trim();return cleaned.replaceAll("\\s+",""); }

    public static final class NEWFriend {
        private final String name;
        private NEWFriend(String name) { this.name = name; }
        public String getName() { return name; }
    }
}
