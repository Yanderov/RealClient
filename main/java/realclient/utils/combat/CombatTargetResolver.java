package realclient.utils.combat;

import net.minecraft.entity.LivingEntity;
import realclient.module.impl.combat.newreleon.NEWAttackAura;

public final class CombatTargetResolver {
    private CombatTargetResolver() {
    }

    public static LivingEntity current() {
        NEWAttackAura newAttackAura = NEWAttackAura.getInstance();
        if (newAttackAura != null) {
            LivingEntity target = newAttackAura.getTarget();
            if (target != null) return target;
        }
        return null;
    }
}
