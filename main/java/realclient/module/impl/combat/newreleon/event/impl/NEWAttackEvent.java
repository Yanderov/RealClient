package realclient.module.impl.combat.newreleon.event.impl;

import net.minecraft.entity.Entity;
import realclient.module.impl.combat.newreleon.event.NEWCancellableEvent;

public final class NEWAttackEvent extends NEWCancellableEvent {
    private final Entity target;

    public NEWAttackEvent(Entity target) {
        this.target = target;
    }

    public Entity getTarget() {
        return target;
    }
}
