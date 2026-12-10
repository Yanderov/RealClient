package vesence.wonderful.module;

import net.minecraft.util.math.MathHelper;
import vesence.module.api.Category;
import vesence.module.api.IModule;
import vesence.module.api.Module;
import vesence.utils.combat.CriticalHitMath;
import vesence.wonderful.runtime.WonderfulRuntime;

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
