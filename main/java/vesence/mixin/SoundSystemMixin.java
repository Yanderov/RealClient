package vesence.mixin;

import java.util.Map;
import java.util.List;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.sound.SoundInstance;
import net.minecraft.client.sound.SoundSystem;
import net.minecraft.client.sound.SoundSystem.PlayResult;
import net.minecraft.client.sound.Channel.SourceManager;
import net.minecraft.sound.SoundCategory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import vesence.module.impl.misc.SettingSound;
import vesence.ui.MainScreen;

@Environment(EnvType.CLIENT)
@Mixin({SoundSystem.class})
public abstract class SoundSystemMixin {
   @Shadow
   private Map<SoundInstance, SourceManager> sources;

    @Inject(
        method = {"play"},
        at = {@At("RETURN")}
    )
    private void onSoundPlay(SoundInstance sound, CallbackInfoReturnable<PlayResult> cir) {

        try {
            if (!MainScreen.isMenuMusicSound(sound) || sources == null) return;
            for (SoundInstance active : List.copyOf(sources.keySet())) {
                if (active != sound && MainScreen.isMenuMusicSound(active)) {
                    MinecraftClient.getInstance().getSoundManager().stop(active);
                }
            }
        } catch (Throwable ignored) {
        }
    }

    @Inject(
        method = "getAdjustedVolume(Lnet/minecraft/client/sound/SoundInstance;)F",
        at = @At("RETURN"),
        cancellable = true
    )
    private void vesence$adjustSoundVolume(SoundInstance sound, CallbackInfoReturnable<Float> cir) {
        try {
            if (sound != null && sound.getId() != null) {
                cir.setReturnValue(SettingSound.adjustVolume(
                        sound.getId().getNamespace(),
                        sound.getId().getPath(),
                        cir.getReturnValue()));
            }
            if (MainScreen.shouldMuteVanillaMenuMusic()
                    && sound != null && sound.getCategory() == SoundCategory.MUSIC
                    && !MainScreen.isMenuMusicSound(sound)) {
                cir.setReturnValue(0.0F);
            }
        } catch (Throwable ignored) {
        }
    }
}
