package realclient.mixin.aura;

import net.minecraft.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(LivingEntity.class)
public interface LivingEntityAccessor {
    @Accessor("jumping")
    boolean aura$isJumping();

    @Accessor("jumpingCooldown")
    int aura$getJumpingCooldown();

    @Accessor("jumpingCooldown")
    void aura$setJumpingCooldown(int value);
}
