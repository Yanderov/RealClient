package realclient.mixin.newreleon;

import net.minecraft.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(LivingEntity.class)
public interface NEWLivingEntityAccessor {
    @Accessor("jumping")
    boolean newreleon$isJumping();

    @Accessor("jumpingCooldown")
    int newreleon$getJumpingCooldown();

    @Accessor("jumpingCooldown")
    void newreleon$setJumpingCooldown(int value);
}
