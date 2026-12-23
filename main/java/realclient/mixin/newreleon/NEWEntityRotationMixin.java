package realclient.mixin.newreleon;

import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import realclient.module.impl.combat.newreleon.aura.NEWAngleConnection;

@Mixin(Entity.class)
public abstract class NEWEntityRotationMixin {
    @ModifyVariable(method = "getRotationVector(FF)Lnet/minecraft/util/math/Vec3d;",
            at = @At("HEAD"), ordinal = 0, argsOnly = true)
    private float newreleon$packetPitch(float pitch) {
        return newreleon$isLocal() && NEWAngleConnection.INSTANCE.shouldApplyPacketRotation()
                ? NEWAngleConnection.INSTANCE.getPacketPitch() : pitch;
    }

    @ModifyVariable(method = "getRotationVector(FF)Lnet/minecraft/util/math/Vec3d;",
            at = @At("HEAD"), ordinal = 1, argsOnly = true)
    private float newreleon$packetYaw(float yaw) {
        return newreleon$isLocal() && NEWAngleConnection.INSTANCE.shouldApplyPacketRotation()
                ? NEWAngleConnection.INSTANCE.getPacketYaw() : yaw;
    }

    private boolean newreleon$isLocal() {
        return MinecraftClient.getInstance().player == (Object) this;
    }
}
