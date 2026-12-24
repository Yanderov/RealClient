package realclient.mixin;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.render.LightmapTextureManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import realclient.RealClient;
import realclient.module.impl.visuals.FullBright;

@Environment(EnvType.CLIENT)
@Mixin({LightmapTextureManager.class})
public class LightmapTextureManagerMixin {
   @Redirect(
      method = {"update"},
      at = @At(
         value = "INVOKE",
         target = "Ljava/lang/Double;floatValue()F",
         ordinal = 1
      )
   )
   private float getGammaValue(Double instance) {
      if (RealClient.get != null && RealClient.get.manager != null) {
         FullBright module = RealClient.get.manager.get(FullBright.class);
         if (module != null && module.enable && module.mode.is("Обычный") && module.gammaValue() >= 0.0F) {
            return module.gammaValue();
         }
      }

      return instance.floatValue();
   }
}
