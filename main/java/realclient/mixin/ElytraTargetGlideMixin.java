package realclient.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import realclient.utils.silentrot.elytra.SmartElytraTargeting;

/** Замедление рядом с целью в полёте (ElytraTarget RwNew, Silent LivingEntityGlideVelocityMixin). */
@Environment(EnvType.CLIENT)
@Mixin(LivingEntity.class)
public abstract class ElytraTargetGlideMixin {

    @ModifyReturnValue(method = "calcGlidingVelocity", at = @At("RETURN"))
    private Vec3d silentrot$flightVelocity(Vec3d vector) {
        if (!(((Object) this) instanceof ClientPlayerEntity player)) {
            return vector;
        }
        SmartElytraTargeting smart = SmartElytraTargeting.slowdownActive();
        return smart != null ? smart.applyFlightVelocity(player, vector) : vector;
    }
}
