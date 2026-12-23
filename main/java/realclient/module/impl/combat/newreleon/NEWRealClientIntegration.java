package realclient.module.impl.combat.newreleon;

import net.minecraft.entity.Entity;
import realclient.RealClient;
import realclient.module.impl.player.FreeLook;
import realclient.utils.combat.ServerActionCoordinator;
import realclient.utils.friends.FriendStorage;

public final class NEWRealClientIntegration {
    private NEWRealClientIntegration() {
    }

    public static boolean isFriend(Entity entity) {
        return entity != null && (FriendStorage.isFriend(entity.getName().getString())
                || NEWFriendUtils.isFriend(entity));
    }

    public static boolean isBot(Entity entity) {
        return NEWAntiBot.isBotEntity(entity);
    }

    public static boolean isCombatActionBlocked() {
        return ServerActionCoordinator.isCombatBlocked();
    }

    public static boolean shouldPauseAimAssist() {
        return isCombatActionBlocked() || FreeLook.isActive();
    }

    public static boolean isFreeLookActive() {
        return FreeLook.isActive();
    }

    private static <T extends realclient.module.api.Module> T module(Class<T> type) {
        if (RealClient.get == null || RealClient.get.manager == null) {
            return null;
        }
        return RealClient.get.manager.get(type);
    }
}
