package vesence.mixin;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.render.command.OrderedRenderCommandQueueImpl;
import net.minecraft.client.render.entity.state.EntityRenderState;
import net.minecraft.client.render.state.CameraRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.text.Text;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import vesence.module.impl.visuals.ShaderESP;
import vesence.renderengine.EntityFramebufferCaptureManager;

import java.util.List;

@Environment(EnvType.CLIENT)
@Mixin(OrderedRenderCommandQueueImpl.class)
public abstract class ShaderEspCaptureLabelMixin {
    @Inject(method = "submitShadowPieces", at = @At("HEAD"), cancellable = true)
    private void vesence$skipShadowDuringCapture(MatrixStack matrices, float radius,
                                                  List<EntityRenderState.ShadowPiece> pieces,
                                                  CallbackInfo ci) {

        if (vesence$captureActive()) {
            ci.cancel();
        }
    }

    @Inject(method = "submitLabel", at = @At("HEAD"), cancellable = true)
    private void vesence$skipLabelDuringCapture(MatrixStack matrices, Vec3d pos, int yOffset, Text text,
                                                boolean seeThrough, int light, double distance,
                                                CameraRenderState cameraState, CallbackInfo ci) {

        if (vesence$captureActive()) {
            ci.cancel();
        }
    }

    private static boolean vesence$captureActive() {
        return ShaderESP.isRenderingShaderPass() || EntityFramebufferCaptureManager.isAnyCaptureActive();
    }
}
