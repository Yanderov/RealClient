package vesence.mixin;

import com.mojang.authlib.GameProfile;
import net.minecraft.client.network.message.MessageHandler;
import net.minecraft.network.message.MessageType;
import net.minecraft.network.message.SignedMessage;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import vesence.bots.BotContext;
import vesence.bots.BotManager;
import vesence.bots.BotSession;

/** Chat of a bot goes to its own log (and, optionally, to the chat with its name in front). */
@Mixin(value = MessageHandler.class, priority = 900)
public class BotMessageHandlerMixin {
    private static boolean vesence$record(Text message) {
        BotManager manager = BotManager.get();
        if (BotContext.background()) {
            manager.onChat(BotContext.current(), message);
            return true;
        }
        BotSession view = manager.view();
        if (view != manager.main()) manager.onChat(view, message);
        return false;
    }

    @Inject(method = "onGameMessage", at = @At("HEAD"), cancellable = true)
    private void vesence$gameMessage(Text message, boolean overlay, CallbackInfo ci) {
        if (overlay) {
            if (BotContext.background()) {
                BotContext.current().setActionBar(message.getString());
                ci.cancel();
            }
            return;
        }
        if (vesence$record(message)) ci.cancel();
    }

    @Inject(method = "onChatMessage", at = @At("HEAD"), cancellable = true)
    private void vesence$chatMessage(SignedMessage message, GameProfile sender, MessageType.Parameters params, CallbackInfo ci) {
        if (vesence$record(params.applyChatDecoration(message.getContent()))) ci.cancel();
    }

    @Inject(method = "onProfilelessMessage", at = @At("HEAD"), cancellable = true)
    private void vesence$profilelessMessage(Text content, MessageType.Parameters params, CallbackInfo ci) {
        if (vesence$record(params.applyChatDecoration(content))) ci.cancel();
    }
}
