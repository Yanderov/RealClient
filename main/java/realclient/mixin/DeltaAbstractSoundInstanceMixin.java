package realclient.mixin;

import net.minecraft.client.sound.AbstractSoundInstance;
import net.minecraft.client.sound.SoundInstance;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import realclient.module.impl.delta.DeltaSoundReducer;

@Mixin(AbstractSoundInstance.class)
public abstract class DeltaAbstractSoundInstanceMixin implements SoundInstance {
    @Inject(method = "getVolume", at = @At("RETURN"), cancellable = true)
    private void delta$adjustVolume(CallbackInfoReturnable<Float> cir) {
        if (getId() != null) {
            cir.setReturnValue(DeltaSoundReducer.adjustVolume(getId().getPath(), cir.getReturnValue()));
        }
    }
}
