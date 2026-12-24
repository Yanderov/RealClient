package realclient.module.impl.combat.aura.crit;

import realclient.module.impl.combat.aura.AttackAura;
import realclient.module.impl.combat.aura.event.annotation.SubscribeEvent;
import realclient.module.impl.combat.aura.event.impl.TickEvent;
import realclient.module.impl.combat.aura.event.types.EventPriority;

/** donor AuraHandler equivalent: advances Aura's counter before Aura's own GlobalEvent work. */
public final class CritGlobalTickBridge {
    public static final CritGlobalTickBridge INSTANCE = new CritGlobalTickBridge();

    private CritGlobalTickBridge() {
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    private void onPreTick(TickEvent.NEWPre event) {
        AttackAura aura = AttackAura.getInstance();
        if (aura != null) aura.tickCritGlobalCounter();
    }
}
