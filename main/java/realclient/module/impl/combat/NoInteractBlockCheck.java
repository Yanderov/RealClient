package realclient.module.impl.combat;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.block.Block;
import realclient.RealClient;
import realclient.module.impl.player.NoInteract;

/** Yarn equivalent of Dimasik's NoInteractModule.isBlockValid check used by PendingPredictionState.scan. */
@Environment(EnvType.CLIENT)
final class NoInteractBlockCheck {
    private NoInteractBlockCheck() {
    }

    static boolean isBlocked(Object block) {
        if (!(block instanceof Block b)) {
            return false;
        }
        if (RealClient.get == null || RealClient.get.manager == null) {
            return false;
        }
        NoInteract noInteract = RealClient.get.manager.get(NoInteract.class);
        return noInteract != null && noInteract.shouldBlock(b);
    }
}
