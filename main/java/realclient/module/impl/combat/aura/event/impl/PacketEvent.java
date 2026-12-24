package realclient.module.impl.combat.aura.event.impl;

import net.minecraft.network.packet.Packet;
import realclient.module.impl.combat.aura.event.CancellableEvent;

public final class PacketEvent extends CancellableEvent {
    public enum NEWType {
        SEND,
        RECEIVE
    }

    private final NEWType type;
    private final Packet<?> packet;

    public PacketEvent(NEWType type, Packet<?> packet) {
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
