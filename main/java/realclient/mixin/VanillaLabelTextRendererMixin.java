package realclient.mixin;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import realclient.renderengine.VanillaLabelGlyphCache;

@Environment(EnvType.CLIENT)
@Mixin(TextRenderer.class)
public abstract class VanillaLabelTextRendererMixin {
    private static final String DRAW_TEXT =
            "draw(Lnet/minecraft/text/Text;FFIZLorg/joml/Matrix4f;" +
            "Lnet/minecraft/client/render/VertexConsumerProvider;" +
            "Lnet/minecraft/client/font/TextRenderer$TextLayerType;II)V";
    private static final String DRAW_ORDERED_TEXT =
            "draw(Lnet/minecraft/text/OrderedText;FFIZLorg/joml/Matrix4f;" +
            "Lnet/minecraft/client/render/VertexConsumerProvider;" +
            "Lnet/minecraft/client/font/TextRenderer$TextLayerType;II)V";

    @Inject(method = DRAW_TEXT, at = @At("HEAD"), cancellable = true)
    private void realclient$drawCachedLabel(Text text, float x, float y, int color, boolean shadow,
                                          Matrix4f matrix, VertexConsumerProvider consumers,
                                          TextRenderer.TextLayerType layerType, int backgroundColor,
                                          int light, CallbackInfo ci) {
        TextRenderer renderer = (TextRenderer) (Object) this;
        if (VanillaLabelGlyphCache.drawLabel(renderer, text, x, y, color, shadow,
                matrix, consumers, layerType, backgroundColor, light)) {
            ci.cancel();
        }
    }

    @Redirect(method = DRAW_ORDERED_TEXT, at = @At(value = "INVOKE", target =
            "Lnet/minecraft/client/font/TextRenderer;prepare(Lnet/minecraft/text/OrderedText;FFIZZI)" +
            "Lnet/minecraft/client/font/TextRenderer$GlyphDrawable;"))
    private TextRenderer.GlyphDrawable realclient$reuseTextDisplayLayout(TextRenderer renderer, OrderedText text,
                                                                       float x, float y, int color, boolean shadow,
                                                                       boolean inverse, int backgroundColor) {
        return VanillaLabelGlyphCache.prepareTextDisplay(renderer, text, x, y, color, shadow, inverse, backgroundColor);
    }
}
