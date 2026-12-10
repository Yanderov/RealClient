package vesence.wui.client.modules.impl.combat;

import net.minecraft.entity.LivingEntity;
import vesence.Vesence;
import vesence.module.impl.combat.newreleon.NEWAttackAura;

/** The client's attack aura as seen by the wonderful target HUD. */
public final class Aura {
    public boolean isEnable() {
        if (Vesence.get == null || Vesence.get.manager == null) return false;
        NEWAttackAura aura = Vesence.get.manager.get(NEWAttackAura.class);
        return aura != null && aura.enable;
    }

    public LivingEntity getTarget() {
        return NEWAttackAura.target;
    }
}
