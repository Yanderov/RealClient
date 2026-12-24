package realclient.mixin.aura;

import net.minecraft.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(LivingEntity.class)
public interface LivingEntityAccessor {
    @Accessor("jumping")
    boolean realclient$isJumping();

    @Accessor("jumpingCooldown")
    int realclient$getJumpingCooldown();

    @Accessor("jumpingCooldown")
    void realclient$setJumpingCooldown(int value);
}
