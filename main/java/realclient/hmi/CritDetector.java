package realclient.hmi;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;

@Environment(EnvType.CLIENT)
public final class CritDetector {

    private CritDetector() {
    }

    public static boolean isCriticalAttack(PlayerEntity player, Entity target) {
        if (player == null) {
            return false;
        }
        return player.getAttackCooldownProgress(0.5f) > 0.9f
                && player.fallDistance > 0.0f
                && !player.isOnGround()
                && !player.isClimbing()
                && !player.isTouchingWater()
                && !player.hasStatusEffect(StatusEffects.BLINDNESS)
                && !player.hasVehicle()
                && !player.isSprinting()
                && target instanceof LivingEntity;
    }
}
