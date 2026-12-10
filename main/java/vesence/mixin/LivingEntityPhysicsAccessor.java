package vesence.mixin;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Физика LivingEntity для симуляторов Phobia (PlayerMovementSimulator, CriticalAttackTiming). */
@Environment(EnvType.CLIENT)
@Mixin(LivingEntity.class)
public interface LivingEntityPhysicsAccessor {

    @Invoker("getEffectiveGravity")
    double phobia$getEffectiveGravity();

    @Accessor("ticksSinceLastAttack")
    int phobia$getAttackStrengthTicker();

    @Accessor("jumping")
    boolean phobia$isJumping();

    @Accessor("jumpingCooldown")
    int getNoJumpDelay();

    @Accessor("jumpingCooldown")
    void setNoJumpDelay(int value);
}
