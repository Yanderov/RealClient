package vesence.module.impl.combat.newreleon;

import net.minecraft.entity.Entity;
import vesence.Vesence;
import vesence.module.impl.player.FreeLook;
import vesence.utils.combat.ServerActionCoordinator;
import vesence.utils.friends.FriendStorage;

public final class NEWVesenceIntegration {
    private NEWVesenceIntegration() {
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

    private static <T extends vesence.module.api.Module> T module(Class<T> type) {
        if (Vesence.get == null || Vesence.get.manager == null) {
            return null;
        }
        return Vesence.get.manager.get(type);
    }
}
