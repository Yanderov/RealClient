package realclient.mixin;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.font.TrueTypeFontLoader;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Bakes the RealClient TTF font at the GUI scale so its glyphs map 1:1 to screen pixels (see GameFontScale). */
@Environment(EnvType.CLIENT)
@Mixin(TrueTypeFontLoader.class)
public abstract class TrueTypeFontLoaderMixin {
    @Shadow
    @Final
    private Identifier location;

    @ModifyArg(
        method = "load",
        at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/font/TrueTypeFont;<init>(Ljava/nio/ByteBuffer;Lorg/lwjgl/util/freetype/FT_Face;FFFFLjava/lang/String;)V"),
        index = 3)
    private float realclient$guiScaleOversample(float oversample) {
        if (this.location == null || !"realclient".equals(this.location.getNamespace())) return oversample;
        return realclient.utils.font.GameFontScale.oversample();
    }
}
