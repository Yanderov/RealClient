package realclient.module.impl.combat.aura.event.impl;

import net.minecraft.util.Hand;
import realclient.module.impl.combat.aura.event.CancellableEvent;

public final class UsingItemEvent extends CancellableEvent {
    public static final byte ON = 0;
    public static final byte POST = 1;

    private final byte type;
    private final Hand hand;

    public UsingItemEvent(byte type) {
        this(type, null);
    }

    public UsingItemEvent(byte type, Hand hand) {
        this.type = type;
        this.hand = hand;
    }

    public byte getType() {
        return type;
    }

    public Hand getHand() {
        return hand;
    }
}
