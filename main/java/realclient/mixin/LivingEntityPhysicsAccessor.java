package realclient.mixin;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Физика LivingEntity для симуляторов Silent (PlayerMovementSimulator, CriticalAttackTiming). */
@Environment(EnvType.CLIENT)
@Mixin(LivingEntity.class)
public interface LivingEntityPhysicsAccessor {

    @Invoker("getEffectiveGravity")
    double silentrot$getEffectiveGravity();

    @Accessor("ticksSinceLastAttack")
    int silentrot$getAttackStrengthTicker();

    @Accessor("jumping")
    boolean silentrot$isJumping();

    @Accessor("jumpingCooldown")
    int getNoJumpDelay();

    @Accessor("jumpingCooldown")
    void setNoJumpDelay(int value);
}
