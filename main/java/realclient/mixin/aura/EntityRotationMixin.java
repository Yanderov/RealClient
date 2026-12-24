package realclient.mixin.aura;

import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import realclient.module.impl.combat.aura.AngleConnection;

@Mixin(Entity.class)
public abstract class EntityRotationMixin {
    @ModifyVariable(method = "getRotationVector(FF)Lnet/minecraft/util/math/Vec3d;",
            at = @At("HEAD"), ordinal = 0, argsOnly = true)
    private float realclient$packetPitch(float pitch) {
        return realclient$isLocal() && AngleConnection.INSTANCE.shouldApplyPacketRotation()
                ? AngleConnection.INSTANCE.getPacketPitch() : pitch;
    }

    @ModifyVariable(method = "getRotationVector(FF)Lnet/minecraft/util/math/Vec3d;",
            at = @At("HEAD"), ordinal = 1, argsOnly = true)
    private float realclient$packetYaw(float yaw) {
        return realclient$isLocal() && AngleConnection.INSTANCE.shouldApplyPacketRotation()
                ? AngleConnection.INSTANCE.getPacketYaw() : yaw;
    }

    private boolean realclient$isLocal() {
        return MinecraftClient.getInstance().player == (Object) this;
    }
}
