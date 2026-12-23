package realclient.module.impl.combat.newreleon.aura.deltacrit;

import realclient.module.impl.combat.newreleon.NEWAttackAura;
import realclient.module.impl.combat.newreleon.event.annotation.NEWSubscribeEvent;
import realclient.module.impl.combat.newreleon.event.impl.NEWTickEvent;
import realclient.module.impl.combat.newreleon.event.types.NEWEventPriority;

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
