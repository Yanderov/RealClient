package realclient.module.impl.combat.aura.event.impl;

import realclient.module.impl.combat.aura.event.AuraEvent;
import realclient.module.impl.combat.aura.event.types.EventPhase;

public final class RotationUpdateEvent implements AuraEvent {
    private final EventPhase phase;

    public RotationUpdateEvent(EventPhase phase) {
        this.phase = phase;
    }

    public EventPhase getPhase() {
        return phase;
    }

    public boolean isPre() {
        return phase == EventPhase.PRE;
    }

    public boolean isPost() {
        return phase == EventPhase.POST;
    }
}
