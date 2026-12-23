package realclient.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.item.HeldItemRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Hand;
import org.spongepowered.asm.mixin.Mixin;
import realclient.module.impl.visuals.ShaderHands;

@Mixin(HeldItemRenderer.class)
public abstract class ItemFillHeldItemRendererMixin {
    @WrapMethod(method = "renderFirstPersonItem")
    private void realclient$renderItemFill(
            AbstractClientPlayerEntity player,
            float tickProgress,
            float pitch,
            Hand hand,
            float swingProgress,
            ItemStack item,
            float equipProgress,
            MatrixStack matrices,
            OrderedRenderCommandQueue queue,
            int light,
            Operation<Void> original
    ) {
        ShaderHands shaderHands = ShaderHands.INSTANCE;
        if (!ShaderHands.isItemFillActive() || player.isUsingSpyglass()) {
            original.call(player, tickProgress, pitch, hand, swingProgress, item,
                    equipProgress, matrices, queue, light);
            return;
        }

        try {
            shaderHands.updateItemFillUniforms();
            ShaderHands.setRenderingItemFill(true);
            original.call(player, tickProgress, pitch, hand, swingProgress, item,
                    equipProgress, matrices, queue, light);
        } finally {
            ShaderHands.setRenderingItemFill(false);
        }
    }
}
