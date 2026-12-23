package realclient.mixin;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import realclient.module.impl.visuals.Ambience;

@Environment(EnvType.CLIENT)
@Mixin(World.class)
public class ClientWorldWeatherMixin {

    @Inject(method = "getRainGradient", at = @At("RETURN"), cancellable = true)
    private void realclient$overrideRainGradient(float tickProgress, CallbackInfoReturnable<Float> cir) {
        if ((Object) this instanceof ClientWorld && Ambience.shouldOverrideWeather()) {
            cir.setReturnValue(Ambience.getRainGradient(cir.getReturnValueF()));
        }
    }

    @Inject(method = "getThunderGradient", at = @At("RETURN"), cancellable = true)
    private void realclient$overrideThunderGradient(float tickProgress, CallbackInfoReturnable<Float> cir) {
        if ((Object) this instanceof ClientWorld && Ambience.shouldOverrideWeather()) {
            cir.setReturnValue(Ambience.getThunderGradient(cir.getReturnValueF()));
        }
    }
}
