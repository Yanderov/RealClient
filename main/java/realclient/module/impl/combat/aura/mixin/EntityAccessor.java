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
    boolean realclient$isHorizontalCollision();

    @Accessor("verticalCollision")
    boolean realclient$isVerticalCollision();

    @Accessor("fluidHeight")
    Object2DoubleMap<TagKey<Fluid>> realclient$getFluidHeight();

    @Accessor("submergedFluidTag")
    Set<TagKey<Fluid>> realclient$getSubmergedFluidTag();
}
