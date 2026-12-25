package realclient.mixin;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import realclient.RealClient;
import realclient.module.impl.visuals.FullBright;

/**
 * Dimasik EntityRendererMixin.applyAdaptiveFullBright port:
 * EntityRenderer.getLight RETURN -> FullBright.calculateVec(packed, probePos).
 */
@Environment(EnvType.CLIENT)
@Mixin({EntityRenderer.class})
public class EntityRendererFullBrightMixin {
   @Inject(method = {"getLight"}, at = {@At("RETURN")}, cancellable = true)
   private void realclient$applyAdaptiveFullBright(Entity entity, float delta, CallbackInfoReturnable<Integer> cir) {
      if (RealClient.get != null && RealClient.get.manager != null) {
         FullBright module = RealClient.get.manager.get(FullBright.class);
         if (module != null && module.isActive()) {
            cir.setReturnValue(module.calculateVec(cir.getReturnValue(), entity.getClientCameraPosVec(delta)));
         }
      }
   }
}
