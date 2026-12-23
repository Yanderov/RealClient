package realclient.mixin;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import realclient.bots.BotContext;

@Mixin(ClientPlayerEntity.class)
public class BotPlayerMixin {
    /** A background player still has to move and send its position, although the camera is not on it. */
    @Inject(method = "isCamera", at = @At("HEAD"), cancellable = true)
    private void realclient$botIsCamera(CallbackInfoReturnable<Boolean> cir) {
        if (BotContext.background() && MinecraftClient.getInstance().player == (Object) this) cir.setReturnValue(true);
    }
}
