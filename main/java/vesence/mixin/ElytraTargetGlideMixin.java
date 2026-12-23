package vesence.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import vesence.module.impl.movement.ElytraMotion;
import vesence.utils.phobia.elytra.SmartElytraTargeting;

/** Замедление рядом с целью в полёте (ElytraTarget RwNew, Phobia LivingEntityGlideVelocityMixin). */
@Environment(EnvType.CLIENT)
@Mixin(LivingEntity.class)
public abstract class ElytraTargetGlideMixin {

    @ModifyReturnValue(method = "calcGlidingVelocity", at = @At("RETURN"))
    private Vec3d phobia$flightVelocity(Vec3d vector) {
        if (!(((Object) this) instanceof ClientPlayerEntity player)) {
            return vector;
        }
        // ElytraMotion freeze: authoritative zero-ish drift while the target is in zone.
        Vec3d frozen = ElytraMotion.frozenVelocity(player);
        if (frozen != null) {
            return frozen;
        }
        SmartElytraTargeting smart = SmartElytraTargeting.active();
        return smart != null ? smart.applyFlightVelocity(player, vector) : vector;
    }
}
