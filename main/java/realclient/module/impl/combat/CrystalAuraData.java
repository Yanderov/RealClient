package realclient.module.impl.combat;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.entity.player.PlayerEntity;

/**
 * Yarn port of Dimasik's CrystalAuraData (AutoTrap handoff).
 * Source AutoTrapModule maps to RealClient AutoTrap resolved via the module manager.
 */
@Environment(EnvType.CLIENT)
public final class CrystalAuraData {
    private CrystalAuraData() {
    }

    public static boolean isValid() {
        AutoTrap autoTrapModule = realclient.RealClient.get == null || realclient.RealClient.get.manager == null
                ? null : realclient.RealClient.get.manager.get(AutoTrap.class);
        return autoTrapModule != null && autoTrapModule.isValid();
    }

    public static PlayerEntity resolvePlayer() {
        AutoTrap autoTrapModule = realclient.RealClient.get == null || realclient.RealClient.get.manager == null
                ? null : realclient.RealClient.get.manager.get(AutoTrap.class);
        return autoTrapModule == null ? null : autoTrapModule.resolvePlayer();
    }
}
