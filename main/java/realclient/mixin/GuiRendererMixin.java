package realclient.mixin;

import com.mojang.blaze3d.buffers.GpuBufferSlice;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.util.math.MatrixStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import realclient.RealClient;
import realclient.module.impl.misc.BetterMinecraft;
import realclient.utils.commands.suggestions.CommandSuggestionPostGuiRenderer;

@Environment(EnvType.CLIENT)
@Mixin(GuiRenderer.class)
public abstract class GuiRendererMixin {

   @Inject(method = "render(Lcom/mojang/blaze3d/buffers/GpuBufferSlice;)V", at = @At("RETURN"), require = 0, expect = 0)
   private void realclient$renderPostGuiOverlays(GpuBufferSlice fogBuffer, CallbackInfo ci) {
      if (RealClient.isModInitialized()) {
         BetterMinecraft.renderPostGuiOverlays();
         CommandSuggestionPostGuiRenderer.renderQueued();
      }
   }
}
