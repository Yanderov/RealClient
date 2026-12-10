package vesence.mixin;

import net.minecraft.entity.projectile.FishingBobberEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import vesence.access.FishingBobberEntityAccessor;

@Mixin(FishingBobberEntity.class)
public interface FishingBobberEntityAccessorMixin extends FishingBobberEntityAccessor {
    @Override
    @Accessor("caughtFish")
    boolean vesence$isBiting();
}
