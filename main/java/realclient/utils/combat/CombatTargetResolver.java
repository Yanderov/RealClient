package realclient.utils.combat;

import net.minecraft.entity.LivingEntity;
import realclient.module.impl.combat.aura.AttackAura;

public final class CombatTargetResolver {
    private CombatTargetResolver() {
    }

    public static LivingEntity current() {
        AttackAura newAttackAura = AttackAura.getInstance();
        if (newAttackAura != null) {
            LivingEntity target = newAttackAura.getTarget();
            if (target != null) return target;
        }
        return null;
    }
}
