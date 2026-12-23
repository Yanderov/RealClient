package realclient.module.impl.combat.newreleon.event.impl;

import realclient.module.impl.combat.newreleon.event.NEWEvent;
import realclient.module.impl.combat.newreleon.event.types.NEWEventPhase;

public final class NEWRotationUpdateEvent implements NEWEvent {
    private final NEWEventPhase phase;

    public NEWRotationUpdateEvent(NEWEventPhase phase) {
        this.phase = phase;
    }

    public NEWEventPhase getPhase() {
        return phase;
    }

    public boolean isPre() {
        return phase == NEWEventPhase.PRE;
    }

    public boolean isPost() {
        return phase == NEWEventPhase.POST;
    }
}
