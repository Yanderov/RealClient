package realclient.mixin;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.network.packet.s2c.play.ExplosionS2CPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import realclient.event.EventManager;
import realclient.zenith.event.ZExplosionEvent;

@Environment(EnvType.CLIENT)
@Mixin(ClientPlayNetworkHandler.class)
public abstract class ZenithNetworkHandlerMixin {
    /** Explosion packet on the game thread: CrystalAura syncs crystals destroyed by it. */
    @Inject(method = "onExplosion", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/network/NetworkThreadUtils;forceMainThread(Lnet/minecraft/network/packet/Packet;Lnet/minecraft/network/listener/PacketListener;Lnet/minecraft/network/PacketApplyBatcher;)V",
            shift = At.Shift.AFTER))
    private void zenith$explosionApplied(ExplosionS2CPacket packet, CallbackInfo ci) {
        EventManager.call(new ZExplosionEvent(packet.center(), packet.radius()));
    }
}
