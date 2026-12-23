package realclient.zenith;

import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.Vec3d;

/**
 * Zenith tracked the exact server position deltas of players with a mixin. Here the movement over the last client
 * tick stands in for the last server delta, and the position is never considered stale.
 */
public final class ServerPositionTracker {
    private ServerPositionTracker() {
    }

    public static Vec3d getServerDelta(PlayerEntity player) {
        return new Vec3d(player.getX() - player.lastX, player.getY() - player.lastY, player.getZ() - player.lastZ);
    }

    public static int getServerPosAge(PlayerEntity player) {
        return 0;
    }
}
