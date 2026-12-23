package realclient.mixin.newreleon;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import realclient.module.impl.combat.newreleon.NEWAttackAura;
import realclient.module.impl.combat.newreleon.NEWMoveUtil;
import realclient.module.impl.combat.newreleon.aura.NEWAngleConnection;

@Mixin(ClientPlayerEntity.class)
public abstract class NEWClientPlayerEntityMixin {
    @Shadow private float lastYawClient;
    @Shadow private float lastPitchClient;
    @Shadow @Final public ClientPlayNetworkHandler networkHandler;
    @Unique private double newreleon$prevX;
    @Unique private double newreleon$prevZ;
    @Unique private float newreleon$prevBodyYaw;

    @ModifyExpressionValue(method = {"sendMovementPackets", "tick"},
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/network/ClientPlayerEntity;getYaw()F"), require = 0)
    private float newreleon$packetYaw(float original) {
        ClientPlayerEntity player = (ClientPlayerEntity) (Object) this;
        NEWAngleConnection controller = NEWAngleConnection.INSTANCE;
        if (!controller.shouldApplyPacketRotation()) {
            newreleon$prevBodyYaw = original;
            newreleon$prevX = player.getX();
            newreleon$prevZ = player.getZ();
            return original;
        }
        float yaw = controller.getPacketYaw();
        float bodyYaw = NEWMoveUtil.calculateBodyYaw(yaw, newreleon$prevBodyYaw,
                newreleon$prevX, newreleon$prevZ, player.getX(), player.getZ(),
                player.getHandSwingProgress(1.0F));
        newreleon$prevBodyYaw = bodyYaw;
        newreleon$prevX = player.getX();
        newreleon$prevZ = player.getZ();
        player.setBodyYaw(bodyYaw);
        return yaw;
    }

    @ModifyExpressionValue(method = {"sendMovementPackets", "tick"},
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/network/ClientPlayerEntity;getPitch()F"), require = 0)
    private float newreleon$packetPitch(float original) {
        return NEWAngleConnection.INSTANCE.shouldApplyPacketRotation()
                ? NEWAngleConnection.INSTANCE.getPacketPitch() : original;
    }

    @Inject(method = "sendMovementPackets", at = @At("TAIL"))
    private void newreleon$ensureRotationPacket(CallbackInfo ci) {
        NEWAngleConnection controller = NEWAngleConnection.INSTANCE;
        NEWAttackAura aura = NEWAttackAura.getInstance();
        boolean queued = aura != null && aura.hasQueuedAttack();
        if (!controller.shouldApplyPacketRotation()) {
            if (queued) aura.flushQueuedAttack();
            return;
        }
        ClientPlayerEntity player = (ClientPlayerEntity) (Object) this;
        float yaw = controller.getPacketYaw();
        float pitch = controller.getPacketPitch();
        if (Math.abs(yaw - lastYawClient) > 1.0E-3F || Math.abs(pitch - lastPitchClient) > 1.0E-3F) {
            networkHandler.sendPacket(new PlayerMoveC2SPacket.LookAndOnGround(
                    yaw, pitch, player.isOnGround(), player.horizontalCollision));
            lastYawClient = yaw;
            lastPitchClient = pitch;
        }
        if (queued) aura.flushQueuedAttack();
    }
}
