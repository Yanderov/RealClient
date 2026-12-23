package realclient.mixin;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.render.Frustum;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.state.EntityRenderState;
import net.minecraft.client.render.state.CameraRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.entity.decoration.DisplayEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import realclient.RealClient;
import realclient.module.impl.visuals.NoRender;
import realclient.module.impl.visuals.Nametags;
import realclient.module.impl.visuals.ShaderESP;
import realclient.renderengine.EntityFramebufferCaptureManager;

@Environment(EnvType.CLIENT)
@Mixin(EntityRenderer.class)
public class NoRenderEntityRendererMixin {
    @Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true)
    private void realclient$hideFullyFadedShaderEspPlayer(Entity entity, Frustum frustum, double x, double y, double z,
                                                        CallbackInfoReturnable<Boolean> cir) {

        if ((entity instanceof ArmorStandEntity
                || entity instanceof DisplayEntity.ItemDisplayEntity
                || entity instanceof DisplayEntity.BlockDisplayEntity)
                && NoRender.isElementActive("Серверные декорации")) {
            cir.setReturnValue(false);
            return;
        }
        if (!ShaderESP.isRenderingShaderPass() && !EntityFramebufferCaptureManager.isAnyCaptureActive()
                && ShaderESP.shouldHideClosePlayer(entity)) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "getShadowRadius", at = @At("HEAD"), cancellable = true)
    private void realclient$hideShadow(EntityRenderState state, CallbackInfoReturnable<Float> cir) {

        if (realclient$captureActive()) {
            cir.setReturnValue(0.0F);
            return;
        }
        if (!RealClient.isModInitialized()) return;
        NoRender nr = RealClient.get.manager.get(NoRender.class);
        if (nr != null && nr.enable && NoRender.elements.get("Тени")) {
            cir.setReturnValue(0.0F);
        }
    }

    @Inject(method = "renderLabelIfPresent", at = @At("HEAD"), cancellable = true)
    private void realclient$hideNameInCapture(EntityRenderState state, MatrixStack matrices,
                                           OrderedRenderCommandQueue queue, CameraRenderState cameraState,
                                           CallbackInfo ci) {

        if (realclient$captureActive()) {
            ci.cancel();
            return;
        }
        if (RealClient.isModInitialized()) {
            Nametags nametags = RealClient.get.manager.get(Nametags.class);
            if (nametags != null && nametags.hidesVanillaRenderState(state.entityType)) {
                ci.cancel();
                return;
            }
        }
        if (state.entityType == EntityType.ARMOR_STAND
                && NoRender.isElementActive("Серверные неймтеги")) {
            ci.cancel();
        }
    }

    private static boolean realclient$captureActive() {

        return ShaderESP.isRenderingShaderPass() || EntityFramebufferCaptureManager.isAnyCaptureActive();
    }
}
