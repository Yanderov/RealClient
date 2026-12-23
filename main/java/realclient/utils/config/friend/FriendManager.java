package realclient.utils.config.friend;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import ru.fruzz.xtzprotect.sdk.annotations.Exclude;
import ru.fruzz.xtzprotect.sdk.annotations.Native;
import realclient.RealClient;
import realclient.utils.friends.FriendStorage;

import java.util.ArrayList;
import java.util.List;

@Environment(EnvType.CLIENT)
@Native
public class FriendManager {
   public static MinecraftClient mc = MinecraftClient.getInstance();

   public static void init() {

      syncFromStorage();

      FriendStorage.setOnChangeCallback(FriendManager::syncFromStorage);
   }

    @Exclude
   private static void syncFromStorage() {
      Friend.friends.clear();
      for (String name : FriendStorage.getFriends()) {
         Friend.friends.add(new Friend(name));
      }
   }

   public void add(String name) {
      FriendStorage.addFriend(name);
      syncFromStorage();
   }

    @Exclude
   public Friend getFriend(String friend) {
      return Friend.friends.stream().filter(isFriend -> isFriend.getName().equalsIgnoreCase(friend)).findFirst().orElse(null);
   }

   public boolean isFriend(String friend) {
      return FriendStorage.isFriend(friend);
   }

   public void remove(String name) {
      FriendStorage.removeFriend(name);
      syncFromStorage();
   }

   public void clearFriend() {
      FriendStorage.clearFriends();
      syncFromStorage();
   }

    @Exclude
   public static List<Friend> getFriends() {
      return Friend.friends;
   }
    @Exclude
   public static boolean getNearFriends(String name) {
      if (mc.world == null) return false;
      return mc.world.getPlayers().stream().anyMatch(player -> player.getName().getString().equals(name));
   }
}
