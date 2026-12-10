package vesence.mixin;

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
import vesence.cosmetics.CosmeticHeld;
import vesence.cosmetics.CosmeticItem;
import vesence.cosmetics.CosmeticRender;

/** A held item with a cosmetic skin draws the skin instead of itself. */
@Mixin(ItemRenderState.class)
public abstract class CosmeticItemStateMixin implements CosmeticHeld {
    @Shadow
    ItemDisplayContext displayContext;

    @Unique
    private CosmeticItem vesence$cosmetic;

    @Override
    public void vesence$setCosmetic(CosmeticItem item) {
        this.vesence$cosmetic = item;
    }

    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void vesence$renderCosmetic(MatrixStack matrices, OrderedRenderCommandQueue queue, int light, int overlay,
                                        int outline, CallbackInfo ci) {
        CosmeticItem item = this.vesence$cosmetic;
        if (item == null || item.mesh() == null) return;
        ItemRenderState.LayerRenderState[] layers = ((ItemRenderStateAccessor) this).vesence$getLayers();
        Transformation vanilla = layers.length > 0 && layers[0] != null ? ((ItemLayerAccessor) layers[0]).vesence$transform() : null;
        CosmeticRender.held(matrices, queue, light, item, this.displayContext, vanilla);
        ci.cancel();
    }
}
