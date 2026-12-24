package realclient.module.impl.player.autobp;

import net.minecraft.network.packet.Packet;
import realclient.event.Event;

public class BpPacketEvent extends Event {
    public Packet<?> f_JhdB14CaWj;
    public boolean f_receive;

    public BpPacketEvent(Packet<?> packet, boolean receive) {
        this.f_JhdB14CaWj = packet;
        this.f_receive = receive;
    }

    public boolean a() {
        return this.f_receive;
    }

    public Packet<?> A() {
        return this.f_JhdB14CaWj;
    }
}
