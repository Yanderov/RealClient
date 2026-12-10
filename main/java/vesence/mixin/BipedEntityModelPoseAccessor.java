package vesence.mixin;

import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(BipedEntityModel.class)
public interface BipedEntityModelPoseAccessor {
    @Accessor("head") ModelPart vesence$getHead();
    @Accessor("body") ModelPart vesence$getBody();
    @Accessor("rightArm") ModelPart vesence$getRightArm();
    @Accessor("leftArm") ModelPart vesence$getLeftArm();
    @Accessor("rightLeg") ModelPart vesence$getRightLeg();
    @Accessor("leftLeg") ModelPart vesence$getLeftLeg();
}
