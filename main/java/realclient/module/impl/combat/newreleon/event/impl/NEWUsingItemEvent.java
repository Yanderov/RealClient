package realclient.module.impl.combat.newreleon.event.impl;

import net.minecraft.util.Hand;
import realclient.module.impl.combat.newreleon.event.NEWCancellableEvent;

public final class NEWUsingItemEvent extends NEWCancellableEvent {
    public static final byte ON = 0;
    public static final byte POST = 1;

    private final byte type;
    private final Hand hand;

    public NEWUsingItemEvent(byte type) {
        this(type, null);
    }

    public NEWUsingItemEvent(byte type, Hand hand) {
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
