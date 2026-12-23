package realclient.mixin;

import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.item.ItemRenderState;
import net.minecraft.client.render.model.json.Transformation;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemDisplayContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import realclient.cosmetics.CosmeticHeld;
import realclient.cosmetics.CosmeticItem;
import realclient.cosmetics.CosmeticRender;

/** A held item with a cosmetic skin draws the skin instead of itself. */
@Mixin(ItemRenderState.class)
public abstract class CosmeticItemStateMixin implements CosmeticHeld {
    @Shadow
    ItemDisplayContext displayContext;

    @Unique
    private CosmeticItem realclient$cosmetic;

    @Override
    public void realclient$setCosmetic(CosmeticItem item) {
        this.realclient$cosmetic = item;
    }

    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void realclient$renderCosmetic(MatrixStack matrices, OrderedRenderCommandQueue queue, int light, int overlay,
                                        int outline, CallbackInfo ci) {
        CosmeticItem item = this.realclient$cosmetic;
        if (item == null || item.mesh() == null) return;
        ItemRenderState.LayerRenderState[] layers = ((ItemRenderStateAccessor) this).realclient$getLayers();
        Transformation vanilla = layers.length > 0 && layers[0] != null ? ((ItemLayerAccessor) layers[0]).realclient$transform() : null;
        CosmeticRender.held(matrices, queue, light, item, this.displayContext, vanilla);
        ci.cancel();
    }
}
