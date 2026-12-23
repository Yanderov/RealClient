package realclient.zenith.event;

import net.minecraft.entity.Entity;
import realclient.event.Event;

/** An entity was added to the client world. */
public class ZEntitySpawnEvent extends Event {
    private final Entity entity;

    public ZEntitySpawnEvent(Entity entity) {
        this.entity = entity;
    }

    public Entity getEntity() {
        return entity;
    }
}
