package realclient.wonderful.module;

import net.minecraft.util.math.MathHelper;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.utils.combat.CriticalHitMath;
import realclient.wonderful.runtime.WonderfulRuntime;

@IModule(name = "TpsSync", description = "Синхронизация задержки атак с TPS", category = Category.COMBAT, bind = -1)
public final class WonderfulTpsSync extends Module {
    public WonderfulTpsSync() {
        WonderfulRuntime.getInstance().attachTpsSync(this);
    }

    public float getCurrentTps() {
        return MathHelper.clamp(WonderfulRuntime.getInstance().getTpsCalculator().getTps(), 0.1F, 20.0F);
    }

    public long getAdjustedCooldown(long baseCooldown) {
        if (!enable) return baseCooldown;
        return CriticalHitMath.tpsAdjustedCooldown(baseCooldown, getCurrentTps());
    }
}
