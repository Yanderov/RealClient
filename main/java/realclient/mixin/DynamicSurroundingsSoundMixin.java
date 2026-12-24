package realclient.mixin;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.sound.Channel;
import net.minecraft.client.sound.SoundInstance;
import net.minecraft.client.sound.SoundSystem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import realclient.module.impl.visuals.DynamicSurroundings;

import java.util.Map;

/** DynamicSurroundings sound hooks: per-tick source iteration and sound-start notification. */
@Environment(EnvType.CLIENT)
@Mixin(SoundSystem.class)
public abstract class DynamicSurroundingsSoundMixin {

    @Shadow
    private Map<SoundInstance, Channel.SourceManager> sources;

    @Inject(method = "tick(Z)V", at = @At("HEAD"))
    private void realclient$dynamicSurroundingsTick(boolean paused, CallbackInfo ci) {
        try {
            DynamicSurroundings module = DynamicSurroundings.getInstance();
            if (module != null && module.enable) {
                module.onSoundTick(sources);
            }
        } catch (Throwable ignored) {
        }
    }

    @Inject(method = "play(Lnet/minecraft/client/sound/SoundInstance;)Lnet/minecraft/client/sound/SoundSystem$PlayResult;",
            at = @At("RETURN"))
    private void realclient$dynamicSurroundingsPlay(SoundInstance sound, CallbackInfoReturnable<SoundSystem.PlayResult> cir) {
        try {
            DynamicSurroundings module = DynamicSurroundings.getInstance();
            if (module != null && module.enable) {
                Channel.SourceManager manager = sources != null ? sources.get(sound) : null;
                module.onSoundStarted(sound, manager);
            }
        } catch (Throwable ignored) {
        }
    }
}
