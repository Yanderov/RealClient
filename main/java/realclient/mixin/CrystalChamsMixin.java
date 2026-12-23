package realclient.mixin;

import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.EndCrystalEntityRenderer;
import net.minecraft.client.render.entity.state.EndCrystalEntityRenderState;
import net.minecraft.client.render.state.CameraRenderState;
import net.minecraft.client.util.math.MatrixStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import realclient.module.impl.visuals.CrystalChams;

/**
 * Crystal Chams hooks (ported from CatLean's EndCrystalRendererMixin): hide the vanilla crystal,
 * apply the extra scale after the vanilla scale call, and replace the Y bob with the module's own.
 */
@Mixin(EndCrystalEntityRenderer.class)
public abstract class CrystalChamsMixin {

    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void realclient$hideCrystal(EndCrystalEntityRenderState state, MatrixStack matrices,
                                     OrderedRenderCommandQueue queue, CameraRenderState camera,
                                     CallbackInfo ci) {
        CrystalChams module = CrystalChams.INSTANCE;
        if (module != null && module.enable && module.shouldHideVanilla()) {
            ci.cancel();
        }
    }

    @Inject(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/util/math/MatrixStack;scale(FFF)V"))
    private void realclient$crystalScale(EndCrystalEntityRenderState state, MatrixStack matrices,
                                      OrderedRenderCommandQueue queue, CameraRenderState camera,
                                      CallbackInfo ci) {
        CrystalChams module = CrystalChams.INSTANCE;
        if (module == null || !module.enable) return;
        float scale = module.crystalScale(state.age);
        matrices.scale(scale, scale, scale);
    }

    @Inject(method = "getYOffset", at = @At("HEAD"), cancellable = true)
    private static void realclient$crystalYOffset(float amount, CallbackInfoReturnable<Float> cir) {
        CrystalChams module = CrystalChams.INSTANCE;
        if (module != null && module.enable) {
            cir.setReturnValue(module.crystalYOffset(amount));
        }
    }
}
