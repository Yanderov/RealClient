package realclient.utils.friends;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import ru.fruzz.xtzprotect.sdk.annotations.Exclude;
import ru.fruzz.xtzprotect.sdk.annotations.Native;
import realclient.module.impl.delta.friend.DeltaFriendProcessor;

import java.util.HashSet;
import java.util.Set;

@Environment(EnvType.CLIENT)
@Native
public class FriendStorage {
    public static void addFriend(String name) {
        DeltaFriendProcessor.INSTANCE.add(name);
        DeltaFriendProcessor.INSTANCE.save();
    }

    public static void removeFriend(String name) {
        DeltaFriendProcessor.INSTANCE.remove(name);
        DeltaFriendProcessor.INSTANCE.save();
    }

    @Exclude
    public static boolean isFriend(String name) {
        return DeltaFriendProcessor.INSTANCE.contains(name);
    }

    @Exclude
    public static Set<String> getFriends() {
        Set<String> result = new HashSet<>();
        DeltaFriendProcessor.INSTANCE.friends().forEach(friend -> result.add(friend.name()));
        return result;
    }

    public static void clearFriends() {
        DeltaFriendProcessor.INSTANCE.clear();
        DeltaFriendProcessor.INSTANCE.save();
    }

    @Exclude
    public static void setOnChangeCallback(Runnable callback) {
        DeltaFriendProcessor.INSTANCE.setChangeCallback(callback);
    }
}
