package vesence.mixin;

import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.client.render.entity.feature.FeatureRendererContext;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import vesence.module.impl.visuals.AttributesBackItemsFeatureRenderer;
import vesence.remote.ClickGuiPanelFeatureRenderer;

@Mixin(PlayerEntityRenderer.class)
public abstract class PlayerEntityRendererAttributesBackItemsMixin {
    @SuppressWarnings({"unchecked", "rawtypes"})
    @Inject(method = "<init>", at = @At("TAIL"))
    private void vesence$addAttributesBackItems(EntityRendererFactory.Context context, boolean slim, CallbackInfo ci) {
        FeatureRendererContext<PlayerEntityRenderState, PlayerEntityModel> renderer =
                (FeatureRendererContext) (Object) this;
        ((LivingEntityRendererFeatureAccessor) (Object) this)
                .vesence$addFeature(new AttributesBackItemsFeatureRenderer(renderer, context));
        ((LivingEntityRendererFeatureAccessor) (Object) this)
                .vesence$addFeature(new ClickGuiPanelFeatureRenderer(renderer));
        ((LivingEntityRendererFeatureAccessor) (Object) this)
                .vesence$addFeature(new vesence.cosmetics.CosmeticsFeature(renderer));
    }
}
