package realclient.mixin.aura;

import net.minecraft.network.ClientConnection;
import net.minecraft.network.listener.PacketListener;
import net.minecraft.network.packet.Packet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import realclient.module.impl.combat.aura.CombatRuntime;
import realclient.module.impl.combat.aura.event.impl.PacketEvent;

@Mixin(ClientConnection.class)
public abstract class ClientConnectionMixin {
    @Inject(method = "handlePacket", at = @At("HEAD"), cancellable = true)
    private static <T extends PacketListener> void realclient$receive(
            Packet<T> packet, PacketListener listener, CallbackInfo ci) {
        PacketEvent event = CombatRuntime.postEvent(
                new PacketEvent(PacketEvent.Type.RECEIVE, packet));
        if (event.isCancelled()) ci.cancel();
    }

    @Inject(method = "send(Lnet/minecraft/network/packet/Packet;)V", at = @At("HEAD"), cancellable = true)
    private void realclient$send(Packet<?> packet, CallbackInfo ci) {
        PacketEvent event = CombatRuntime.postEvent(
                new PacketEvent(PacketEvent.Type.SEND, packet));
        if (event.isCancelled()) ci.cancel();
    }
}
