package vesence.event.impl;

import net.minecraft.network.packet.Packet;
import vesence.event.Event;

public final class EventPacketPostSend extends Event {
   private final Packet<?> packet;

   public EventPacketPostSend(Packet<?> packet) {
      this.packet = packet;
   }

   public Packet<?> getPacket() {
      return packet;
   }
}
