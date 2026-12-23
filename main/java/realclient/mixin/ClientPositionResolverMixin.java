package realclient.mixin;

import realclient.utils.silentrot.access.PositionInterpolatorTargets;
import realclient.utils.silentrot.access.EntityRotationAccessor;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.PositionInterpolator;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.network.packet.s2c.play.EntityPositionSyncS2CPacket;
import net.minecraft.network.packet.s2c.play.EntityS2CPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Запоминает углы игроков из пакетов движения: ElytraPrediction берёт «разрешённый» yaw/pitch оттуда. */
@Environment(EnvType.CLIENT)
@Mixin(ClientPlayNetworkHandler.class)
public abstract class ClientPositionResolverMixin {

    @Shadow
    private ClientWorld world;

    @Inject(method = "onEntity", at = @At("TAIL"))
    private void silentrot$resolveMove(EntityS2CPacket packet, CallbackInfo callback) {
        Entity entity = packet.getEntity(this.world);
        if (entity instanceof PlayerEntity) {
            PositionInterpolator interpolator = entity.getInterpolator();
            PositionInterpolatorTargets target = interpolator instanceof PositionInterpolatorTargets targets ? targets : null;
            float yaw = packet.hasRotation() ? packet.getYaw() : (target != null ? target.silentrot$targetYaw(entity.getYaw()) : entity.getYaw());
            float pitch = packet.hasRotation() ? packet.getPitch() : (target != null ? target.silentrot$targetPitch(entity.getPitch()) : entity.getPitch());
            ((EntityRotationAccessor) entity).silentrot$resolve(yaw, pitch);
        }
    }

    @Inject(method = "onEntityPositionSync", at = @At("TAIL"))
    private void silentrot$resolveSync(EntityPositionSyncS2CPacket packet, CallbackInfo callback) {
        Entity entity = this.world.getEntityById(packet.id());
        if (entity instanceof PlayerEntity) {
            ((EntityRotationAccessor) entity).silentrot$resolve(packet.values().yaw(), packet.values().pitch());
        }
    }
}
