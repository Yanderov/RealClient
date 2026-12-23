package realclient.mixin;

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
import realclient.module.impl.visuals.ShaderESP;
import realclient.renderengine.EntityFramebufferCaptureManager;

import java.util.List;

@Environment(EnvType.CLIENT)
@Mixin(OrderedRenderCommandQueueImpl.class)
public abstract class ShaderEspCaptureLabelMixin {
    @Inject(method = "submitShadowPieces", at = @At("HEAD"), cancellable = true)
    private void realclient$skipShadowDuringCapture(MatrixStack matrices, float radius,
                                                  List<EntityRenderState.ShadowPiece> pieces,
                                                  CallbackInfo ci) {

        if (realclient$captureActive()) {
            ci.cancel();
        }
    }

    @Inject(method = "submitLabel", at = @At("HEAD"), cancellable = true)
    private void realclient$skipLabelDuringCapture(MatrixStack matrices, Vec3d pos, int yOffset, Text text,
                                                boolean seeThrough, int light, double distance,
                                                CameraRenderState cameraState, CallbackInfo ci) {

        if (realclient$captureActive()) {
            ci.cancel();
        }
    }

    private static boolean realclient$captureActive() {
        return ShaderESP.isRenderingShaderPass() || EntityFramebufferCaptureManager.isAnyCaptureActive();
    }
}
