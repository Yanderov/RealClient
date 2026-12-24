package realclient.mixin;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import realclient.module.impl.visuals.Beautify;

/** Beautify: while a styled container draws its background, vanilla container textures are not drawn. */
@Environment(EnvType.CLIENT)
@Mixin(DrawContext.class)
public abstract class BeautifyDrawContextMixin {
   @Inject(method = "drawTexture(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/util/Identifier;IIFFIIII)V",
         at = @At("HEAD"), cancellable = true, require = 0)
   private void realclient$skipContainerTexture(RenderPipeline pipeline, Identifier texture, int x, int y, float u, float v,
                                             int w, int h, int texW, int texH, CallbackInfo ci) {
      if (Beautify.suppressContainerTextures && texture != null && texture.getPath().startsWith("textures/gui/container/")
              && u == 0.0f && v == 0.0f) {
         ci.cancel();
      }
   }

   @Inject(method = "drawTexture(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/util/Identifier;IIFFIIIIII)V",
         at = @At("HEAD"), cancellable = true, require = 0)
   private void realclient$skipContainerTextureRegion(RenderPipeline pipeline, Identifier texture, int x, int y, float u, float v,
                                                   int w, int h, int regionW, int regionH, int texW, int texH, CallbackInfo ci) {
      // Only whole-panel draws (origin 0,0 spanning the texture): sub-region indicators
      // (furnace flame/arrow, progress bars) keep drawing over the glass panel.
      if (Beautify.suppressContainerTextures && texture != null && texture.getPath().startsWith("textures/gui/container/")
              && u == 0.0f && v == 0.0f) {
         ci.cancel();
      }
   }
}
