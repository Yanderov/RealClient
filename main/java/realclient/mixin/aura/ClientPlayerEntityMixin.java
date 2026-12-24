package realclient.mixin.aura;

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
import realclient.module.impl.combat.aura.AttackAura;
import realclient.module.impl.combat.aura.MoveUtil;
import realclient.module.impl.combat.aura.AngleConnection;

@Mixin(ClientPlayerEntity.class)
public abstract class ClientPlayerEntityMixin {
    @Shadow private float lastYawClient;
    @Shadow private float lastPitchClient;
    @Shadow @Final public ClientPlayNetworkHandler networkHandler;
    @Unique private double aura$prevX;
    @Unique private double aura$prevZ;
    @Unique private float aura$prevBodyYaw;

    @ModifyExpressionValue(method = {"sendMovementPackets", "tick"},
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/network/ClientPlayerEntity;getYaw()F"), require = 0)
    private float aura$packetYaw(float original) {
        ClientPlayerEntity player = (ClientPlayerEntity) (Object) this;
        AngleConnection controller = AngleConnection.INSTANCE;
        if (!controller.shouldApplyPacketRotation()) {
            aura$prevBodyYaw = original;
            aura$prevX = player.getX();
            aura$prevZ = player.getZ();
            return original;
        }
        float yaw = controller.getPacketYaw();
        float bodyYaw = MoveUtil.calculateBodyYaw(yaw, aura$prevBodyYaw,
                aura$prevX, aura$prevZ, player.getX(), player.getZ(),
                player.getHandSwingProgress(1.0F));
        aura$prevBodyYaw = bodyYaw;
        aura$prevX = player.getX();
        aura$prevZ = player.getZ();
        player.setBodyYaw(bodyYaw);
        return yaw;
    }

    @ModifyExpressionValue(method = {"sendMovementPackets", "tick"},
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/network/ClientPlayerEntity;getPitch()F"), require = 0)
    private float aura$packetPitch(float original) {
        return AngleConnection.INSTANCE.shouldApplyPacketRotation()
                ? AngleConnection.INSTANCE.getPacketPitch() : original;
    }

    @Inject(method = "sendMovementPackets", at = @At("TAIL"))
    private void aura$ensureRotationPacket(CallbackInfo ci) {
        AngleConnection controller = AngleConnection.INSTANCE;
        AttackAura aura = AttackAura.getInstance();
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
