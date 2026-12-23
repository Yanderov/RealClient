package realclient.mixin;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.DisplayEntityRenderer;
import net.minecraft.client.render.entity.state.TextDisplayEntityRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.decoration.DisplayEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import realclient.module.impl.visuals.NoRender;
import realclient.renderengine.VanillaLabelGlyphCache;

@Environment(EnvType.CLIENT)
@Mixin(DisplayEntityRenderer.TextDisplayEntityRenderer.class)
public abstract class TextDisplayEntityRendererMixin {
    @Inject(
            method = "render(Lnet/minecraft/client/render/entity/state/TextDisplayEntityRenderState;" +
                    "Lnet/minecraft/client/util/math/MatrixStack;" +
                    "Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;IF)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void realclient$hideServerTextDisplay(TextDisplayEntityRenderState state,
                                               MatrixStack matrices,
                                               OrderedRenderCommandQueue queue,
                                               int light,
                                               float opacity,
                                               CallbackInfo ci) {
        if (NoRender.isElementActive("Серверные неймтеги")) {
            ci.cancel();
        }
    }

    @Inject(method = "updateRenderState", at = @At("RETURN"))
    private void realclient$registerStableTextLines(DisplayEntity.TextDisplayEntity entity,
                                                  TextDisplayEntityRenderState state,
                                                  float tickDelta, CallbackInfo ci) {
        VanillaLabelGlyphCache.registerTextDisplayLines(state.textLines);
    }
}
