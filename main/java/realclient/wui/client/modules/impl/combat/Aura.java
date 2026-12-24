package realclient.wui.client.modules.impl.combat;

import net.minecraft.entity.LivingEntity;
import realclient.RealClient;
import realclient.module.impl.combat.aura.AttackAura;

/** The client's attack aura as seen by the wonderful target HUD. */
public final class Aura {
    public boolean isEnable() {
        if (RealClient.get == null || RealClient.get.manager == null) return false;
        AttackAura aura = RealClient.get.manager.get(AttackAura.class);
        return aura != null && aura.enable;
    }

    public LivingEntity getTarget() {
        return AttackAura.target;
    }
}
