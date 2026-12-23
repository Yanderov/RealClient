package realclient.mixin.newreleon;

import it.unimi.dsi.fastutil.objects.Object2DoubleMap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.Set;
import net.minecraft.entity.Entity;
import net.minecraft.fluid.Fluid;
import net.minecraft.registry.tag.TagKey;

@Mixin(Entity.class)
public interface NEWEntityAccessor {
    @Accessor("horizontalCollision")
    boolean newreleon$isHorizontalCollision();

    @Accessor("verticalCollision")
    boolean newreleon$isVerticalCollision();

    @Accessor("fluidHeight")
    Object2DoubleMap<TagKey<Fluid>> newreleon$getFluidHeight();

    @Accessor("submergedFluidTag")
    Set<TagKey<Fluid>> newreleon$getSubmergedFluidTag();
}
