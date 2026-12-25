package realclient.mixin;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.render.WorldRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import realclient.RealClient;
import realclient.module.impl.visuals.NoRender;

@Environment(EnvType.CLIENT)
@Mixin(WorldRenderer.class)
public class NoRenderWorldRendererMixin {
   @Inject(method = "renderWeather", at = @At("HEAD"), cancellable = true)
   private void onRenderWeather(CallbackInfo ci) {
      if (RealClient.get.manager.get(NoRender.class).enable && NoRender.elements.get("Дождь")) {
         ci.cancel();
      }
   }

   @Inject(method = "renderClouds", at = @At("HEAD"), cancellable = true)
   private void realclient$onRenderClouds(CallbackInfo ci) {
      NoRender nr = RealClient.get.manager.get(NoRender.class);
      if (nr != null && nr.enable && NoRender.elements.get("Clouds")) {
         ci.cancel();
      }
   }

   @Inject(method = "renderBlockEntities", at = @At("HEAD"), cancellable = true)
   private void realclient$onRenderBlockEntities(CallbackInfo ci) {
      NoRender nr = RealClient.get.manager.get(NoRender.class);
      if (nr != null && nr.enable && NoRender.elements.get("Блок-сущности")) {
         ci.cancel();
      }
   }
}
