package realclient.module.impl.combat;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.entity.player.PlayerEntity;

/**
 * Handoff to the trap module: true while a WebTrap placement sequence runs.
 * (Was AutoTrap handoff; AutoTrap replaced by the restored native WebTrap.)
 */
@Environment(EnvType.CLIENT)
public final class CrystalAuraData {
    private CrystalAuraData() {
    }

    public static boolean isValid() {
        return WebTrap.isRunningStatic();
    }

    public static PlayerEntity resolvePlayer() {
        WebTrap webTrapModule = realclient.RealClient.get == null || realclient.RealClient.get.manager == null
                ? null : realclient.RealClient.get.manager.get(WebTrap.class);
        return webTrapModule == null ? null : webTrapModule.targetPlayer();
    }
}
