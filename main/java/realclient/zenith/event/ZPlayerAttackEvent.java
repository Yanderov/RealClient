package realclient.zenith.event;

import net.minecraft.entity.Entity;
import realclient.event.Event;

/** A player entity is attacking (fired at the head of PlayerEntity.attack). */
public class ZPlayerAttackEvent extends Event {
    private final net.minecraft.entity.player.PlayerEntity attacker;
    private final Entity target;

    public ZPlayerAttackEvent(net.minecraft.entity.player.PlayerEntity attacker, Entity target) {
        this.attacker = attacker;
        this.target = target;
    }

    public net.minecraft.entity.player.PlayerEntity getAttacker() {
        return attacker;
    }

    public Entity getTarget() {
        return target;
    }
}
