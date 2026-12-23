package realclient.mixin.newreleon;

import net.minecraft.network.packet.c2s.play.PlayerInteractItemC2SPacket;
import net.minecraft.util.Hand;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import realclient.module.impl.combat.newreleon.aura.NEWAngleConnection;
import realclient.utils.player.ServerAssistUseGuard;

@Mixin(PlayerInteractItemC2SPacket.class)
public abstract class NEWPlayerInteractItemC2SPacketMixin {
    @Mutable @Shadow @Final private float yaw;
    @Mutable @Shadow @Final private float pitch;

    @Inject(method = "<init>(Lnet/minecraft/util/Hand;IFF)V", at = @At("RETURN"), require = 0)
    private void newreleon$rotation(Hand hand, int sequence, float yaw, float pitch, CallbackInfo ci) {
        if (ServerAssistUseGuard.isActive()) return;
        if (NEWAngleConnection.INSTANCE.shouldApplyPacketRotation()) {
            this.yaw = NEWAngleConnection.INSTANCE.getPacketYaw();
            this.pitch = NEWAngleConnection.INSTANCE.getPacketPitch();
        }
    }
}
