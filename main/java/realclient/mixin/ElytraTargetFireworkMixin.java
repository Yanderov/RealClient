package realclient.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.projectile.FireworkRocketEntity;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import realclient.module.impl.combat.ElytraTarget;

/** Skycore am hook reduced to the ElytraTarget part: capture look, notify on the first boost add. */
@Environment(EnvType.CLIENT)
@Mixin(FireworkRocketEntity.class)
public abstract class ElytraTargetFireworkMixin {

    @Shadow
    private LivingEntity shooter;

    @Unique
    private Vec3d realclient$look;

    @ModifyExpressionValue(
            method = {"tick()V"},
            at = {@At(value = "INVOKE", target = "Lnet/minecraft/entity/LivingEntity;getRotationVector()Lnet/minecraft/util/math/Vec3d;")})
    private Vec3d realclient$captureLook(Vec3d look) {
        this.realclient$look = look;
        return look;
    }

    @WrapOperation(
            method = {"tick()V"},
            at = {@At(value = "INVOKE", target = "Lnet/minecraft/util/math/Vec3d;add(DDD)Lnet/minecraft/util/math/Vec3d;", ordinal = 0)})
    private Vec3d realclient$notifyFirework(Vec3d velocity, double x, double y, double z, Operation<Vec3d> original) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (this.shooter != null && client.player != null && this.shooter == client.player && client.player.isGliding()) {
            ElytraTarget target = ElytraTarget.getInstance();
            if (target != null && target.enable) {
                target.onFirework(this.shooter);
            }
            realclient.module.impl.movement.ElytraBooster booster = realclient.module.impl.movement.ElytraBooster.getInstance();
            if (booster != null && booster.enable) {
                Vec3d look = this.realclient$look != null ? this.realclient$look : client.player.getRotationVec(1.0F);
                Vec3d boost = booster.onFireworkBoost(look, velocity);
                return boost != null ? original.call(velocity, boost.x, boost.y, boost.z) : original.call(velocity, x, y, z);
            }
        }
        return original.call(velocity, x, y, z);
    }
}
