package realclient.mixin;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.command.BatchingRenderCommandQueue;
import net.minecraft.client.render.command.LabelCommandRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import realclient.renderengine.VanillaLabelGlyphCache;

@Environment(EnvType.CLIENT)
@Mixin(LabelCommandRenderer.class)
public abstract class VanillaLabelRendererMixin {
    @Inject(method = "render", at = @At("HEAD"))
    private void realclient$beginLabelBatch(BatchingRenderCommandQueue commands,
                                          VertexConsumerProvider.Immediate consumers,
                                          TextRenderer textRenderer, CallbackInfo ci) {
        VanillaLabelGlyphCache.beginLabelBatch();
    }

    @Inject(method = "render", at = @At("RETURN"))
    private void realclient$endLabelBatch(BatchingRenderCommandQueue commands,
                                        VertexConsumerProvider.Immediate consumers,
                                        TextRenderer textRenderer, CallbackInfo ci) {
        VanillaLabelGlyphCache.endLabelBatch();
    }
}
