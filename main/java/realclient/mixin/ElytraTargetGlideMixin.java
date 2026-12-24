package realclient.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import realclient.module.impl.combat.ElytraTarget;

/** Skycore cj glide hook: ElytraTarget slowdown on the local player's gliding velocity. */
@Environment(EnvType.CLIENT)
@Mixin(LivingEntity.class)
public abstract class ElytraTargetGlideMixin {

    @ModifyReturnValue(method = "calcGlidingVelocity", at = @At("RETURN"))
    private Vec3d realclient$gliding(Vec3d velocity) {
        if (!(((Object) this) instanceof ClientPlayerEntity)) {
            return velocity;
        }
        ElytraTarget target = ElytraTarget.getInstance();
        realclient.module.impl.movement.ElytraBooster booster = realclient.module.impl.movement.ElytraBooster.getInstance();
        Vec3d result = velocity;
        if (target != null && target.enable) {
            result = target.onGlidingVelocity(result);
        }
        if (booster != null && booster.enable) {
            result = booster.onGlidingVelocity(result);
        }
        return result;
    }
}
