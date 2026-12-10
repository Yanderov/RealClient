package vesence.mixin;

import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import vesence.module.impl.visuals.CustomModels;
import vesence.module.impl.visuals.SillyCatModel;

@Mixin(PlayerEntityModel.class)
public abstract class PlayerEntityModelCustomModelsMixin {
    @Inject(method = "setAngles(Lnet/minecraft/client/render/entity/state/PlayerEntityRenderState;)V", at = @At("TAIL"))
    private void vesence$toggleVanillaBody(PlayerEntityRenderState state, CallbackInfo ci) {
        PlayerEntityModel model = (PlayerEntityModel) (Object) this;
        try {
            if (!SillyCatModel.isPlayerBodyModel(model)) return;
            boolean renderCustomModel = CustomModels.shouldRender(state);
            if (renderCustomModel) {
                BipedEntityModelPoseAccessor pose = (BipedEntityModelPoseAccessor) (Object) model;
                SillyCatModel.captureVanillaPose(state, pose.vesence$getHead(), pose.vesence$getBody(),
                        pose.vesence$getRightArm(), pose.vesence$getLeftArm(),
                        pose.vesence$getRightLeg(), pose.vesence$getLeftLeg());
            }
            model.getRootPart().visible = !renderCustomModel;
        } catch (Throwable ignored) {
            // A class file briefly unavailable mid-recompile must not crash the render thread:
            // fall back to the vanilla body for this frame.
            try {
                model.getRootPart().visible = true;
            } catch (Throwable ignoredAgain) {
            }
        }
    }
}
