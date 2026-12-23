package realclient.mixin;

import net.minecraft.client.render.GameRenderer;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import realclient.bots.BotContext;

@Mixin(value = GameRenderer.class, priority = 900)
public class BotGameRendererMixin {
    @Inject(method = "showFloatingItem", at = @At("HEAD"), cancellable = true)
    private void realclient$botTotem(ItemStack stack, CallbackInfo ci) {
        if (BotContext.background()) ci.cancel();
    }
}
