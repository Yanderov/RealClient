package realclient.mixin;

import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.client.render.entity.state.LivingEntityRenderState;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.util.math.ColorHelper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import realclient.RealClient;
import realclient.module.impl.visuals.Nametags;
import realclient.module.impl.visuals.SeeInvisibles;
import realclient.module.impl.visuals.HitEffect;

@Mixin(LivingEntityRenderer.class)
public class LivingEntityRendererMixin {
    @Unique
    private static final Map<LivingEntityRenderState, Integer> realclient$stateEntityIds = new WeakHashMap<>();

    @Inject(method = "updateRenderState", at = @At("HEAD"))
    private void realclient$captureHitAnimationEntity(LivingEntity entity, LivingEntityRenderState state,
                                                    float tickDelta, CallbackInfo ci) {
        realclient$stateEntityIds.put(state, entity.getId());
    }

    @Inject(method = "scale", at = @At("TAIL"))
    private void realclient$applyHitAnimationScale(LivingEntityRenderState state, MatrixStack matrices,
                                                 CallbackInfo ci) {
        if (RealClient.get == null || RealClient.get.manager == null || !state.hurt) return;

        HitEffect hitAnimation = RealClient.get.manager.get(HitEffect.class);
        if (hitAnimation == null || !hitAnimation.enable) return;

        Integer entityId = realclient$stateEntityIds.get(state);
        if (entityId == null) return;

        float[] squish = hitAnimation.getSquish(entityId);
        if (squish != null) {
            matrices.scale(squish[0], squish[1], squish[0]);
        }
    }

    @Redirect(method = "render",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/util/math/ColorHelper;mix(II)I"))
    private int onColorMix(int j, int mixColor) {
        if (j == 0x26FFFFFF) {
            if (RealClient.isModInitialized()) {
                SeeInvisibles module = RealClient.get.manager.get(SeeInvisibles.class);
                if (module != null && module.enable) {
                    int alpha = module.alpha.get().intValue();
                    j = (alpha << 24) | 0xFFFFFF;
                }
            }
        }
        return ColorHelper.mix(j, mixColor);
    }

    @Inject(method = "hasLabel(Lnet/minecraft/entity/LivingEntity;D)Z", at = @At("HEAD"), cancellable = true)
    private void onHasLabel(LivingEntity entity, double distance, CallbackInfoReturnable<Boolean> cir) {
        if (RealClient.get == null || RealClient.get.manager == null) return;

        Nametags nametags = RealClient.get.manager.get(Nametags.class);
        if (nametags != null && nametags.enable && nametags.hidesVanillaLabel(entity)) {
            cir.setReturnValue(false);
        }
    }

}
