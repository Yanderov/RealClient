package realclient.mixin;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.GenericContainerScreen;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.client.gui.screen.ingame.ShulkerBoxScreen;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import realclient.module.impl.visuals.Beautify;

/** Beautify: skips the vanilla background texture of the inventory, chests and shulker boxes. */
@Environment(EnvType.CLIENT)
@Mixin({GenericContainerScreen.class, ShulkerBoxScreen.class, InventoryScreen.class})
public abstract class BeautifyContainerTextureMixin {
    @Redirect(method = "drawBackground", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/DrawContext;drawTexture(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/util/Identifier;IIFFIIII)V"),
            require = 0)
    private void realclient$skipVanillaBackground(DrawContext context, RenderPipeline pipeline, Identifier texture,
                                               int x, int y, float u, float v, int w, int h, int texW, int texH) {
        if (Beautify.inventory()) return;
        context.drawTexture(pipeline, texture, x, y, u, v, w, h, texW, texH);
    }

    @Redirect(method = "drawForeground", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/DrawContext;drawText(Lnet/minecraft/client/font/TextRenderer;Lnet/minecraft/text/Text;IIIZ)V"),
            require = 0)
    private void realclient$lightTitle(DrawContext context, TextRenderer textRenderer, Text text, int tx, int ty, int color, boolean shadow) {
        if (Beautify.inventory()) {
            context.drawText(textRenderer, text, tx, ty, 0xFFE8E8EE, false);
        } else {
            context.drawText(textRenderer, text, tx, ty, color, shadow);
        }
    }
}
