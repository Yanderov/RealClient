package realclient.wui.client.modules.impl.combat.tsaura;

import net.minecraft.entity.LivingEntity;

/** The client has a single aura; this one is never active. */
public final class TSAura {
    public boolean isEnable() {
        return false;
    }

    public LivingEntity getTarget() {
        return null;
    }
}
