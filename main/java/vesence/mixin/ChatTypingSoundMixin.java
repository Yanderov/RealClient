package vesence.mixin;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import vesence.module.impl.visuals.Beautify;
import vesence.utils.render.utils.SoundUtil;

/** Beautify: the same soft typing sound as the client GUI search, while typing in chat. */
@Environment(EnvType.CLIENT)
@Mixin(TextFieldWidget.class)
public abstract class ChatTypingSoundMixin {
    @Inject(method = "write", at = @At("HEAD"))
    private void vesence$typingSound(String text, CallbackInfo ci) {
        if (text != null && !text.isEmpty() && vesence$inChat()) {
            SoundUtil.playUi("searchtyping", 0.1F);
        }
    }

    @Inject(method = "eraseCharacters", at = @At("HEAD"))
    private void vesence$eraseSound(int characterOffset, CallbackInfo ci) {
        if (vesence$inChat()) SoundUtil.playUi("searchtyping", 0.07F);
    }

    private static boolean vesence$inChat() {
        MinecraftClient client = MinecraftClient.getInstance();
        return client != null && client.currentScreen instanceof ChatScreen && Beautify.chatTypingSound();
    }
}
