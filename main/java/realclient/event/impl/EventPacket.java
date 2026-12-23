package realclient.event.impl;

import lombok.Generated;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.network.packet.Packet;
import realclient.event.Event;

@Environment(EnvType.CLIENT)
public class EventPacket extends Event {
   private Packet<?> packet;
   private boolean send;

   public boolean isSend() {
      return this.send;
   }

   @Generated
   public Packet<?> getPacket() {
      return this.packet;
   }

   @Generated
   public boolean isReceive() {
      return !this.send;
   }

   @Generated
   public void setPacket(Packet<?> packet) {
      this.packet = packet;
   }

   @Generated
   public void setSend(boolean send) {
      this.send = send;
   }

   @Generated
   public EventPacket(Packet<?> packet, boolean send) {
      this.packet = packet;
      this.send = send;
   }
}
