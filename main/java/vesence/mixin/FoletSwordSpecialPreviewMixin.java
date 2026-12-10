package vesence.mixin;

import com.mojang.blaze3d.textures.FilterMode;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.render.SpecialGuiElementRenderer;
import net.minecraft.client.gui.render.state.GuiRenderState;
import net.minecraft.client.gui.render.state.special.OversizedItemGuiElementRenderState;
import net.minecraft.client.gui.render.state.special.SpecialGuiElementRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import vesence.ui.clickgui.folet.FoletSwordPreview;

@Environment(EnvType.CLIENT)
@Mixin(SpecialGuiElementRenderer.class)
public abstract class FoletSwordSpecialPreviewMixin {
    @Unique private boolean vesence$smoothFoletOutput;

    @Inject(
            method = "renderElement(Lnet/minecraft/client/gui/render/state/special/SpecialGuiElementRenderState;Lnet/minecraft/client/gui/render/state/GuiRenderState;)V",
            at = @At("HEAD"),
            require = 1
    )
    private void vesence$beginFoletOutput(SpecialGuiElementRenderState element,
                                          GuiRenderState state, CallbackInfo ci) {
        vesence$smoothFoletOutput = element instanceof OversizedItemGuiElementRenderState oversized
                && oversized.guiItemRenderState().state()
                instanceof FoletSwordPreview.PreviewItemRenderState;
    }

    @ModifyArg(
            method = "renderElement(Lnet/minecraft/client/gui/render/state/special/SpecialGuiElementRenderState;Lnet/minecraft/client/gui/render/state/GuiRenderState;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gl/SamplerCache;getRepeated(Lcom/mojang/blaze3d/textures/FilterMode;)Lnet/minecraft/client/gl/GpuSampler;"),
            index = 0,
            require = 1
    )
    private FilterMode vesence$filterFoletOutput(FilterMode original) {
        return vesence$smoothFoletOutput ? FilterMode.LINEAR : original;
    }

    @Inject(
            method = "renderElement(Lnet/minecraft/client/gui/render/state/special/SpecialGuiElementRenderState;Lnet/minecraft/client/gui/render/state/GuiRenderState;)V",
            at = @At("RETURN"),
            require = 1
    )
    private void vesence$endFoletOutput(SpecialGuiElementRenderState element,
                                        GuiRenderState state, CallbackInfo ci) {
        vesence$smoothFoletOutput = false;
    }
}
