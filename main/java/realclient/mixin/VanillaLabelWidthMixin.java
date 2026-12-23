package realclient.mixin;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.render.command.LabelCommandRenderer;
import net.minecraft.text.StringVisitable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import realclient.renderengine.VanillaLabelGlyphCache;

@Environment(EnvType.CLIENT)
@Mixin(LabelCommandRenderer.Commands.class)
public abstract class VanillaLabelWidthMixin {
    @Redirect(method = "add", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/client/font/TextRenderer;getWidth(Lnet/minecraft/text/StringVisitable;)I"))
    private int realclient$reuseLabelWidth(TextRenderer renderer, StringVisitable text) {
        return VanillaLabelGlyphCache.getWidth(renderer, text);
    }
}
