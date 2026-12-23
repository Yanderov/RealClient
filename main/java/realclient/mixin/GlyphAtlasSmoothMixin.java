package realclient.mixin;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import java.util.function.Supplier;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.font.GlyphAtlasTexture;
import net.minecraft.client.font.TextRenderLayerSet;
import net.minecraft.client.texture.AbstractTexture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Greyscale glyph atlases (the RealClient TTF font) are sampled linearly. The font is baked at twice the GUI
 * scale, so each screen pixel averages four texels: smooth strokes like the client GUI instead of the jagged
 * nearest sampling. Coloured atlases (the vanilla pixel font, icons) stay pixel sharp.
 */
@Environment(EnvType.CLIENT)
@Mixin(GlyphAtlasTexture.class)
public abstract class GlyphAtlasSmoothMixin extends AbstractTexture {
    @Inject(method = "<init>(Ljava/util/function/Supplier;Lnet/minecraft/client/font/TextRenderLayerSet;Z)V", at = @At("TAIL"))
    private void realclient$smoothGreyscale(Supplier<String> name, TextRenderLayerSet layers, boolean hasColor, CallbackInfo ci) {
        if (!hasColor && realclient.utils.font.GameFontScale.packEnabled()) {
            this.sampler = RenderSystem.getSamplerCache().getRepeated(FilterMode.LINEAR);
        }
    }
}
