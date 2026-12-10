package vesence.mixin;

import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import vesence.module.impl.visuals.ShaderHands;
import vesence.renderengine.itemfill.ItemFillPipeline;

@Mixin(RenderSystem.class)
public class ItemFillRenderSystemMixin {
    @Inject(method = "bindDefaultUniforms(Lcom/mojang/blaze3d/systems/RenderPass;)V", at = @At("TAIL"))
    private static void vesence$bindItemFillUniform(RenderPass renderPass, CallbackInfo ci) {
        if (ShaderHands.isItemFillActive() || ShaderHands.isRenderingItemFill()) {
            renderPass.setUniform("ShaderFogData", ItemFillPipeline.getOrCreateUniformBuffer());
        }
    }
}
