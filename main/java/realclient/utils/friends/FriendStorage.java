package realclient.utils.friends;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import ru.fruzz.xtzprotect.sdk.annotations.Exclude;
import ru.fruzz.xtzprotect.sdk.annotations.Native;
import realclient.module.impl.extra.friend.FriendProcessor;

import java.util.HashSet;
import java.util.Set;

@Environment(EnvType.CLIENT)
@Native
public class FriendStorage {
    public static void addFriend(String name) {
        FriendProcessor.INSTANCE.add(name);
        FriendProcessor.INSTANCE.save();
    }

    public static void removeFriend(String name) {
        FriendProcessor.INSTANCE.remove(name);
        FriendProcessor.INSTANCE.save();
    }

    @Exclude
    public static boolean isFriend(String name) {
        return FriendProcessor.INSTANCE.contains(name);
    }

    @Exclude
    public static Set<String> getFriends() {
        Set<String> result = new HashSet<>();
        FriendProcessor.INSTANCE.friends().forEach(friend -> result.add(friend.name()));
        return result;
    }

    public static void clearFriends() {
        FriendProcessor.INSTANCE.clear();
        FriendProcessor.INSTANCE.save();
    }

    @Exclude
    public static void setOnChangeCallback(Runnable callback) {
        FriendProcessor.INSTANCE.setChangeCallback(callback);
    }
}
