package vesence.module.impl.combat.newreleon.aura.deltacrit;

import vesence.module.impl.combat.newreleon.NEWAttackAura;
import vesence.module.impl.combat.newreleon.event.annotation.NEWSubscribeEvent;
import vesence.module.impl.combat.newreleon.event.impl.NEWTickEvent;
import vesence.module.impl.combat.newreleon.event.types.NEWEventPriority;

/** Delta AuraHandler equivalent: advances Aura's counter before Aura's own GlobalEvent work. */
public final class DeltaCritGlobalTickBridge {
    public static final DeltaCritGlobalTickBridge INSTANCE = new DeltaCritGlobalTickBridge();

    private DeltaCritGlobalTickBridge() {
    }

    @NEWSubscribeEvent(priority = NEWEventPriority.HIGHEST)
    private void onPreTick(NEWTickEvent.NEWPre event) {
        NEWAttackAura aura = NEWAttackAura.getInstance();
        if (aura != null) aura.tickDeltaGlobalCounter();
    }
}
