package realclient.mixin;

import net.minecraft.client.model.Model;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.command.ModelCommandRenderer;
import net.minecraft.client.render.item.ItemRenderState;
import net.minecraft.client.texture.Sprite;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemDisplayContext;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import realclient.module.impl.visuals.ShaderHands;
import realclient.renderengine.itemfill.RenderLayerTextureExtractor;

@Mixin(targets = "net.minecraft.client.render.command.OrderedRenderCommandQueueImpl")
public class ItemFillOrderedRenderCommandQueueMixin {
    @ModifyVariable(
            method = "submitModel(Lnet/minecraft/client/model/Model;Ljava/lang/Object;Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/RenderLayer;IIILnet/minecraft/client/texture/Sprite;ILnet/minecraft/client/render/command/ModelCommandRenderer$CrumblingOverlayCommand;)V",
            at = @At("HEAD"),
            argsOnly = true,
            ordinal = 0
    )
    private RenderLayer realclient$modifyItemFillModelLayer(RenderLayer original) {
        return replaceLayer(original);
    }

    @ModifyVariable(
            method = "submitModel(Lnet/minecraft/client/model/Model;Ljava/lang/Object;Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/RenderLayer;IIILnet/minecraft/client/texture/Sprite;ILnet/minecraft/client/render/command/ModelCommandRenderer$CrumblingOverlayCommand;)V",
            at = @At("HEAD"),
            argsOnly = true,
            ordinal = 2
    )
    private int realclient$modifyItemFillModelTint(int original) {
        return ShaderHands.isRenderingItemFill() ? ShaderHands.getItemFillTint() : original;
    }

    @ModifyVariable(
            method = "submitModelPart(Lnet/minecraft/client/model/ModelPart;Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/RenderLayer;IILnet/minecraft/client/texture/Sprite;ZZILnet/minecraft/client/render/command/ModelCommandRenderer$CrumblingOverlayCommand;I)V",
            at = @At("HEAD"),
            argsOnly = true,
            ordinal = 0
    )
    private RenderLayer realclient$modifyItemFillModelPartLayer(RenderLayer original) {
        return replaceLayer(original);
    }

    @ModifyVariable(
            method = "submitModelPart(Lnet/minecraft/client/model/ModelPart;Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/RenderLayer;IILnet/minecraft/client/texture/Sprite;ZZILnet/minecraft/client/render/command/ModelCommandRenderer$CrumblingOverlayCommand;I)V",
            at = @At("HEAD"),
            argsOnly = true,
            ordinal = 2
    )
    private int realclient$modifyItemFillModelPartTint(int original) {
        return ShaderHands.isRenderingItemFill() ? ShaderHands.getItemFillTint() : original;
    }

    @ModifyVariable(
            method = "submitItem(Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/item/ItemDisplayContext;III[ILjava/util/List;Lnet/minecraft/client/render/RenderLayer;Lnet/minecraft/client/render/item/ItemRenderState$Glint;)V",
            at = @At("HEAD"),
            argsOnly = true,
            ordinal = 0
    )
    private RenderLayer realclient$modifyItemFillItemLayer(RenderLayer original) {
        return replaceLayer(original);
    }

    @Unique
    private static RenderLayer replaceLayer(RenderLayer original) {
        if (!ShaderHands.isRenderingItemFill()) return original;
        Identifier texture = RenderLayerTextureExtractor.getTexture(original);
        RenderLayer replacement = ShaderHands.getItemFillLayer(texture);
        return replacement == null ? original : replacement;
    }
}
