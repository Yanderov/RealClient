package realclient.mixin;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.DrawContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import realclient.module.impl.misc.NameProtect;

@Environment(EnvType.CLIENT)
@Mixin(DrawContext.class)
public class DrawContextNameProtectMixin {

    @ModifyVariable(
        method = "drawTextWithShadow(Lnet/minecraft/client/font/TextRenderer;Ljava/lang/String;III)V",
        at = @At("HEAD"),
        argsOnly = true,
        ordinal = 0
    )
    private String realclient$patchStringShadow(String text) {
        return this.realclient$patch(text);
    }

    @ModifyVariable(
        method = "drawText(Lnet/minecraft/client/font/TextRenderer;Ljava/lang/String;IIIZ)V",
        at = @At("HEAD"),
        argsOnly = true,
        ordinal = 0
    )
    private String realclient$patchString(String text) {
        return this.realclient$patch(text);
    }

    private String realclient$patch(String text) {
        if (text == null || text.isEmpty() || realclient$shouldBypass(text)) {
            return text;
        }
        NameProtect np = NameProtect.getInstance();
        return np != null && np.enable ? np.patchIncomingText(text) : text;
    }

    private static boolean realclient$shouldBypass(String text) {
        String trimmed = text.trim();
        if (trimmed.isEmpty()) {
            return true;
        }
        if (trimmed.length() <= 4 && realclient$isOverlayLike(trimmed)) {
            return true;
        }
        return realclient$isNumericLike(trimmed);
    }

    private static boolean realclient$isNumericLike(String text) {
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            if (Character.isDigit(ch)) continue;
            if (Character.isWhitespace(ch)) continue;
            if (ch == '+' || ch == '-' || ch == '.' || ch == ',' || ch == ':' || ch == '/' || ch == '%') continue;
            return false;
        }
        return true;
    }

    private static boolean realclient$isOverlayLike(String text) {
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            if (Character.isDigit(ch)) continue;
            if (Character.isLetter(ch)) continue;
            if (ch == 'x' || ch == 'X' || ch == '/' || ch == '.') continue;
            return false;
        }
        return true;
    }
}
