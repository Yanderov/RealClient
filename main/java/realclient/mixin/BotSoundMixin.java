package realclient.mixin;

import net.minecraft.client.sound.SoundInstance;
import net.minecraft.client.sound.SoundManager;
import net.minecraft.client.sound.SoundSystem;
import net.minecraft.client.sound.TickableSoundInstance;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import realclient.bots.BotContext;

@Mixin(value = SoundManager.class, priority = 900)
public class BotSoundMixin {
    @Inject(method = "play(Lnet/minecraft/client/sound/SoundInstance;)Lnet/minecraft/client/sound/SoundSystem$PlayResult;",
            at = @At("HEAD"), cancellable = true)
    private void realclient$botSound(SoundInstance sound, CallbackInfoReturnable<SoundSystem.PlayResult> cir) {
        if (BotContext.background()) cir.setReturnValue(SoundSystem.PlayResult.NOT_STARTED);
    }

    @Inject(method = "play(Lnet/minecraft/client/sound/SoundInstance;I)V", at = @At("HEAD"), cancellable = true)
    private void realclient$botDelayedSound(SoundInstance sound, int delay, CallbackInfo ci) {
        if (BotContext.background()) ci.cancel();
    }

    @Inject(method = "playNextTick", at = @At("HEAD"), cancellable = true)
    private void realclient$botTickingSound(TickableSoundInstance sound, CallbackInfo ci) {
        if (BotContext.background()) ci.cancel();
    }
}
