package realclient.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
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
import realclient.utils.silentrot.elytra.ElytraPursuit;
import realclient.utils.silentrot.elytra.SmartElytraTargeting;
import realclient.utils.silentrot.event.FireworkBoostEvent;

/** Наблюдение за фейерверком игрока на элитрах для ElytraTarget (Silent FireworkRocketEntityMixin). */
@Environment(EnvType.CLIENT)
@Mixin(FireworkRocketEntity.class)
public abstract class ElytraTargetFireworkMixin {

    @Shadow
    private LivingEntity shooter;

    @Unique
    private int silentrot$fireworkAge;

    @Unique
    private Vec3d realclient$look;

    @ModifyExpressionValue(
        method = {"tick()V"},
        at = {@At(value = "INVOKE", target = "Lnet/minecraft/entity/LivingEntity;getRotationVector()Lnet/minecraft/util/math/Vec3d;")})
    private Vec3d realclient$captureLook(Vec3d look) {
        this.realclient$look = look;
        return look;
    }

    /** ElytraBoost changes the push speed; ElytraTarget still observes every rocket. */
    @com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation(
        method = {"tick()V"},
        at = {@At(value = "INVOKE", target = "Lnet/minecraft/util/math/Vec3d;add(DDD)Lnet/minecraft/util/math/Vec3d;", ordinal = 0)})
    private Vec3d realclient$elytraBoost(Vec3d velocity, double x, double y, double z,
                                      com.llamalad7.mixinextras.injector.wrapoperation.Operation<Vec3d> original) {
        MinecraftClient client = MinecraftClient.getInstance();
        boolean boosting = this.shooter != null && client.player != null && this.shooter == client.player && client.player.isGliding();
        if (!boosting) {
            this.silentrot$fireworkAge = 0;
            return original.call(velocity, x, y, z);
        }
        FireworkBoostEvent event = new FireworkBoostEvent(1.5F, 1.5F, this.silentrot$fireworkAge++);
        ElytraPursuit.observeRocket(client.player, (FireworkRocketEntity) (Object) this, event);
        SmartElytraTargeting smart = SmartElytraTargeting.slowdownActive();
        if (smart != null) {
            smart.notifyFirework();
        }
        Vec3d r = this.realclient$look;
        if (event.isCancelled() || r == null || (event.getSpeed() == 1.5F && event.getYSpeed() == 1.5F)) {
            return original.call(velocity, x, y, z);
        }
        double speed = event.getSpeed();
        double ySpeed = event.getYSpeed();
        return original.call(velocity,
            r.x * 0.1 + (r.x * speed - velocity.x) * 0.5,
            r.y * 0.1 + (r.y * ySpeed - velocity.y) * 0.5,
            r.z * 0.1 + (r.z * speed - velocity.z) * 0.5);
    }
}
