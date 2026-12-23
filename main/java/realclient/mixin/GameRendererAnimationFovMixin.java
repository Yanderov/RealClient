package realclient.mixin;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.Perspective;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.util.math.MathHelper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import realclient.module.impl.visuals.Animations;
import realclient.utils.render.math.animation.AnimationUtils;
import realclient.utils.render.math.animation.anim.util.Easings;

@Environment(EnvType.CLIENT)
@Mixin(GameRenderer.class)
public abstract class GameRendererAnimationFovMixin {

    @Unique
    private Perspective realclient$lastPerspective;

    @Unique
    private AnimationUtils realclient$zoomAnim;

    @Unique
    private AnimationUtils realclient$perspAnim;

    @Unique
    private AnimationUtils realclient$ensureZoom() {
        if (realclient$zoomAnim == null) {
            realclient$zoomAnim = new AnimationUtils(1.0F, 12.0F, Easings.CUBIC_OUT);
        }
        return realclient$zoomAnim;
    }

    @Unique
    private AnimationUtils realclient$ensurePersp() {
        if (realclient$perspAnim == null) {
            realclient$perspAnim = new AnimationUtils(1.0F, 12.0F, Easings.CUBIC_OUT);
        }
        return realclient$perspAnim;
    }

    @Inject(method = "getFov", at = @At("RETURN"), cancellable = true)
    private void realclient$onGetFov(Camera camera, float tickDelta, boolean changingFov,
                                  CallbackInfoReturnable<Float> cir) {
        Animations animations = Animations.getInstance();
        if (animations == null || !animations.enable) return;

        float fov = cir.getReturnValueF();
        float multiplier = 1.0F;
        boolean changed = false;

        if (animations.isCameraZoomEnabled()) {
            AnimationUtils zoom = realclient$ensureZoom();
            boolean screenOpen = MinecraftClient.getInstance().currentScreen != null;
            float target = screenOpen ? 0.95F : 1.0F;
            zoom.update(target);
            multiplier *= zoom.getValue();
            changed = true;
        }

        if (animations.isPerspectiveEnabled()) {
            Perspective current = MinecraftClient.getInstance().options.getPerspective();
            if (realclient$lastPerspective == null) {
                realclient$lastPerspective = current;
            } else if (current != realclient$lastPerspective) {
                realclient$lastPerspective = current;
                realclient$ensurePersp().setValue(0.7F);
                realclient$ensurePersp().update(1.0F);
            }

            AnimationUtils persp = realclient$ensurePersp();
            if (persp.isAlive()) {
                persp.update(1.0F);
                multiplier *= MathHelper.clamp(persp.getValue(), 0.5F, 1.0F);
                changed = true;
            }
        }

        if (changed) {
            cir.setReturnValue(fov * multiplier);
        }
    }
}
