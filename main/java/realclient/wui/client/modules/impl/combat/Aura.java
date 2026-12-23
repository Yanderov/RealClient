package realclient.wui.client.modules.impl.combat;

import net.minecraft.entity.LivingEntity;
import realclient.RealClient;
import realclient.module.impl.combat.newreleon.NEWAttackAura;

/** The client's attack aura as seen by the wonderful target HUD. */
public final class Aura {
    public boolean isEnable() {
        if (RealClient.get == null || RealClient.get.manager == null) return false;
        NEWAttackAura aura = RealClient.get.manager.get(NEWAttackAura.class);
        return aura != null && aura.enable;
    }

    public LivingEntity getTarget() {
        return NEWAttackAura.target;
    }
}
