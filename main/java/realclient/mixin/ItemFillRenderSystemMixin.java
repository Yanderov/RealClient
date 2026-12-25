package realclient.mixin;

import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import realclient.renderengine.itemfill.ItemFillPipeline;

@Mixin(RenderSystem.class)
public class ItemFillRenderSystemMixin {
    @Inject(method = "bindDefaultUniforms(Lcom/mojang/blaze3d/systems/RenderPass;)V", at = @At("TAIL"))
    private static void realclient$bindItemFillUniform(RenderPass renderPass, CallbackInfo ci) {
        if (false || false) {
            renderPass.setUniform("ShaderFogData", ItemFillPipeline.getOrCreateUniformBuffer());
        }
    }
}
