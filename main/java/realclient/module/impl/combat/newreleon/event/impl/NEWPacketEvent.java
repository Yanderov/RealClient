package realclient.module.impl.combat.newreleon.event.impl;

import net.minecraft.network.packet.Packet;
import realclient.module.impl.combat.newreleon.event.NEWCancellableEvent;

public final class NEWPacketEvent extends NEWCancellableEvent {
    public enum NEWType {
        SEND,
        RECEIVE
    }

    private final NEWType type;
    private final Packet<?> packet;

    public NEWPacketEvent(NEWType type, Packet<?> packet) {
        this.type = type;
        this.packet = packet;
    }

    public NEWType getType() {
        return type;
    }

    public Packet<?> getPacket() {
        return packet;
    }

    public boolean isSend() {
        return type == NEWType.SEND;
    }

    public boolean isReceive() {
        return type == NEWType.RECEIVE;
    }
}
