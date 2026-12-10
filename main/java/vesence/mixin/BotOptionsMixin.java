package vesence.mixin;

import net.minecraft.client.option.GameOptions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import vesence.bots.BotContext;

@Mixin(GameOptions.class)
public class BotOptionsMixin {
    /** A bot's server must not clamp the view distance of the world on screen. */
    @Inject(method = "setServerViewDistance", at = @At("HEAD"), cancellable = true)
    private void vesence$botViewDistance(int distance, CallbackInfo ci) {
        if (BotContext.background()) ci.cancel();
    }
}
