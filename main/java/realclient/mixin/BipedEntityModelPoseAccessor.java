package realclient.mixin;

import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(BipedEntityModel.class)
public interface BipedEntityModelPoseAccessor {
    @Accessor("head") ModelPart realclient$getHead();
    @Accessor("body") ModelPart realclient$getBody();
    @Accessor("rightArm") ModelPart realclient$getRightArm();
    @Accessor("leftArm") ModelPart realclient$getLeftArm();
    @Accessor("rightLeg") ModelPart realclient$getRightLeg();
    @Accessor("leftLeg") ModelPart realclient$getLeftLeg();
}
