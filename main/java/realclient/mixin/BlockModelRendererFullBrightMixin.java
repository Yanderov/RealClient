package realclient.mixin;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.block.BlockState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.BlockRenderView;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import realclient.RealClient;
import realclient.module.impl.visuals.FullBright;

/**
 * Dimasik LightCoordsUtilMixin.applyAdaptiveFullBright port (Yarn route):
 * BlockModelRenderer$BrightnessCache.getInt RETURN -> FullBright.calculatePos(packed, pos).
 * Yarn has no LightCoordsUtil.getLightCoords; the brightness cache is the packed-light
 * source for block models during chunk rebuilds. The nested class is package-private,
 * so the mixin targets it by name.
 */
@Environment(EnvType.CLIENT)
@Mixin(targets = {"net.minecraft.client.render.block.BlockModelRenderer$BrightnessCache"})
public class BlockModelRendererFullBrightMixin {
   @Inject(method = {"getInt"}, at = {@At("RETURN")}, cancellable = true)
   private void realclient$applyAdaptiveFullBright(BlockState state, BlockRenderView view, BlockPos pos, CallbackInfoReturnable<Integer> cir) {
      if (RealClient.get != null && RealClient.get.manager != null) {
         FullBright module = RealClient.get.manager.get(FullBright.class);
         if (module != null && module.isActive()) {
            cir.setReturnValue(module.calculatePos(cir.getReturnValue(), pos));
         }
      }
   }
}
