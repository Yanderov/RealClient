package realclient.mixin;

import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.client.render.entity.feature.FeatureRendererContext;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.entity.PlayerLikeEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import realclient.access.ICustomModelRenderState;
import realclient.module.impl.visuals.SillyCatFeatureRenderer;
import realclient.module.impl.visuals.SillyCatModel;

@Mixin(PlayerEntityRenderer.class)
public abstract class PlayerEntityRendererCustomModelsMixin {
    @Inject(
            method = "updateRenderState(Lnet/minecraft/entity/PlayerLikeEntity;Lnet/minecraft/client/render/entity/state/PlayerEntityRenderState;F)V",
            at = @At("HEAD"))
    private void realclient$resetCustomModelRenderFlags(PlayerLikeEntity player, PlayerEntityRenderState state,
                                                      float tickProgress, CallbackInfo ci) {
        ((ICustomModelRenderState) (Object) state).realclient$setInventoryPreview(false);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    @Inject(method = "<init>", at = @At("TAIL"))
    private void realclient$addSillyCatRenderer(EntityRendererFactory.Context context, boolean slim, CallbackInfo ci) {
        FeatureRendererContext<PlayerEntityRenderState, PlayerEntityModel> renderer =
                (FeatureRendererContext) (Object) this;

        SillyCatModel.registerPlayerBodyModel(renderer.getModel());
        ((LivingEntityRendererFeatureAccessor) (Object) this)
                .realclient$addFeature(new SillyCatFeatureRenderer(renderer, context));
    }
}
