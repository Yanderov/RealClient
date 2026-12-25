package realclient.mixin.aura;

import it.unimi.dsi.fastutil.objects.Object2DoubleMap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.Set;
import net.minecraft.entity.Entity;
import net.minecraft.fluid.Fluid;
import net.minecraft.registry.tag.TagKey;

@Mixin(Entity.class)
public interface EntityAccessor {
    @Accessor("horizontalCollision")
    boolean aura$isHorizontalCollision();

    @Accessor("verticalCollision")
    boolean aura$isVerticalCollision();

    @Accessor("fluidHeight")
    Object2DoubleMap<TagKey<Fluid>> aura$getFluidHeight();

    @Accessor("submergedFluidTag")
    Set<TagKey<Fluid>> aura$getSubmergedFluidTag();
}
