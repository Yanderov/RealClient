package vesence.mixin;

import com.mojang.blaze3d.buffers.GpuBufferSlice;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.gui.render.state.special.OversizedItemGuiElementRenderState;
import net.minecraft.client.render.item.KeyedItemRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.RotationAxis;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;
import vesence.Vesence;
import vesence.module.impl.misc.BetterMinecraft;
import vesence.utils.commands.suggestions.CommandSuggestionPostGuiRenderer;
import vesence.ui.clickgui.folet.FoletSwordPreview;

@Environment(EnvType.CLIENT)
@Mixin(GuiRenderer.class)
public abstract class GuiRendererMixin {

   @ModifyArgs(
           method = "method_72107(ILnet/minecraft/client/gui/render/state/ItemGuiElementRenderState;)V",
           at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/render/OversizedItemGuiElementRenderer;render(Lnet/minecraft/client/gui/render/state/special/SpecialGuiElementRenderState;Lnet/minecraft/client/gui/render/state/GuiRenderState;I)V"),
           require = 1
   )
   private void vesence$supersampleFoletPreview(Args args) {
      Object element = args.get(0);
      if (element instanceof OversizedItemGuiElementRenderState oversized
              && oversized.guiItemRenderState().state() instanceof FoletSwordPreview.PreviewItemRenderState) {
         args.set(2, 8);
      }
   }

   @Inject(
           method = "prepareItemInitially",
           at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/item/KeyedItemRenderState;render(Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;III)V"),
           require = 1
   )
   private void vesence$rotateFoletSwordPreview(KeyedItemRenderState state, MatrixStack matrices,
                                                int x, int y, int size, CallbackInfo ci) {
      if (state instanceof FoletSwordPreview.PreviewItemRenderState preview) {
         matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(preview.yawDegrees()));
         matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(preview.pitchDegrees()));
      }
   }

   @Inject(method = "render(Lcom/mojang/blaze3d/buffers/GpuBufferSlice;)V", at = @At("RETURN"), require = 0, expect = 0)
   private void vesence$renderPostGuiOverlays(GpuBufferSlice fogBuffer, CallbackInfo ci) {
      if (Vesence.isModInitialized()) {
         BetterMinecraft.renderPostGuiOverlays();
         CommandSuggestionPostGuiRenderer.renderQueued();
      }
   }
}
