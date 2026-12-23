package realclient.mixin.newreleon;

import net.minecraft.network.ClientConnection;
import net.minecraft.network.listener.PacketListener;
import net.minecraft.network.packet.Packet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import realclient.module.impl.combat.newreleon.NEWCombatRuntime;
import realclient.module.impl.combat.newreleon.event.impl.NEWPacketEvent;

@Mixin(ClientConnection.class)
public abstract class NEWClientConnectionMixin {
    @Inject(method = "handlePacket", at = @At("HEAD"), cancellable = true)
    private static <T extends PacketListener> void newreleon$receive(
            Packet<T> packet, PacketListener listener, CallbackInfo ci) {
        NEWPacketEvent event = NEWCombatRuntime.postEvent(
                new NEWPacketEvent(NEWPacketEvent.NEWType.RECEIVE, packet));
        if (event.isCancelled()) ci.cancel();
    }

    @Inject(method = "send(Lnet/minecraft/network/packet/Packet;)V", at = @At("HEAD"), cancellable = true)
    private void newreleon$send(Packet<?> packet, CallbackInfo ci) {
        NEWPacketEvent event = NEWCombatRuntime.postEvent(
                new NEWPacketEvent(NEWPacketEvent.NEWType.SEND, packet));
        if (event.isCancelled()) ci.cancel();
    }
}
