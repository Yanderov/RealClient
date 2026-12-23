package realclient.mixin.newreleon;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import realclient.module.impl.combat.newreleon.aura.NEWAngle;
import realclient.module.impl.combat.newreleon.aura.NEWAngleConnection;
import realclient.module.impl.combat.newreleon.aura.NEWAngleConstructor;

@Mixin(LivingEntity.class)
public abstract class NEWLivingEntityMovementMixin {
    @ModifyExpressionValue(method = "jump",
            at = @At(value = "NEW", target = "(DDD)Lnet/minecraft/util/math/Vec3d;"), require = 0)
    private Vec3d newreleon$jump(Vec3d original) {
        if (!newreleon$correcting()) return original;
        float yaw = NEWAngleConnection.INSTANCE.getMoveRotation().getYaw() * MathHelper.RADIANS_PER_DEGREE;
        return new Vec3d(-MathHelper.sin(yaw) * 0.2F, 0.0D, MathHelper.cos(yaw) * 0.2F);
    }

    @ModifyExpressionValue(method = "calcGlidingVelocity",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/LivingEntity;getPitch()F"), require = 0)
    private float newreleon$glidingPitch(float original) {
        return newreleon$correcting() ? NEWAngleConnection.INSTANCE.getRotation().getPitch() : original;
    }

    @ModifyExpressionValue(method = "calcGlidingVelocity",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/LivingEntity;getRotationVector()Lnet/minecraft/util/math/Vec3d;"), require = 0)
    private Vec3d newreleon$glidingVector(Vec3d original) {
        return newreleon$correcting() ? NEWAngleConnection.INSTANCE.getRotation().toVector() : original;
    }

    private boolean newreleon$correcting() {
        if ((Object) this != MinecraftClient.getInstance().player) return false;
        NEWAngle rotation = NEWAngleConnection.INSTANCE.getRotation();
        NEWAngleConstructor plan = NEWAngleConnection.INSTANCE.getCurrentRotationPlan();
        return rotation != null && plan != null && plan.isMoveCorrection() && !plan.isChangeLook();
    }
}
