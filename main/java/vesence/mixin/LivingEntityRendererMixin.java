package vesence.mixin;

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
import vesence.Vesence;
import vesence.module.impl.visuals.Nametags;
import vesence.module.impl.visuals.SeeInvisibles;
import vesence.module.impl.visuals.Chams;
import vesence.module.impl.visuals.HitEffect;

@Mixin(LivingEntityRenderer.class)
public class LivingEntityRendererMixin {
    @Unique
    private static final Map<LivingEntityRenderState, Integer> vesence$stateEntityIds = new WeakHashMap<>();

    @Inject(method = "updateRenderState", at = @At("HEAD"))
    private void vesence$captureHitAnimationEntity(LivingEntity entity, LivingEntityRenderState state,
                                                    float tickDelta, CallbackInfo ci) {
        vesence$stateEntityIds.put(state, entity.getId());
        if (Vesence.get != null && Vesence.get.manager != null) {
            vesence.module.impl.visuals.ImpactNova nova =
                    Vesence.get.manager.get(vesence.module.impl.visuals.ImpactNova.class);
            if (nova != null && nova.isImpacted(entity)) {
                state.outlineColor = vesence.module.impl.visuals.ImpactNova.OUTLINE_MARKER;
            }
        }
    }

    @Inject(method = "scale", at = @At("TAIL"))
    private void vesence$applyHitAnimationScale(LivingEntityRenderState state, MatrixStack matrices,
                                                 CallbackInfo ci) {
        if (Vesence.get == null || Vesence.get.manager == null || !state.hurt) return;

        HitEffect hitAnimation = Vesence.get.manager.get(HitEffect.class);
        if (hitAnimation == null || !hitAnimation.enable) return;

        Integer entityId = vesence$stateEntityIds.get(state);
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
            if (Vesence.isModInitialized()) {
                SeeInvisibles module = Vesence.get.manager.get(SeeInvisibles.class);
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
        if (Vesence.get == null || Vesence.get.manager == null) return;

        Nametags nametags = Vesence.get.manager.get(Nametags.class);
        if (nametags != null && nametags.enable && nametags.hidesVanillaLabel(entity)) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "getRenderLayer", at = @At("HEAD"), cancellable = true)
    private void vesence$hideOriginalChamsModel(LivingEntityRenderState state, boolean showBody,
                                                  boolean translucent, boolean showOutline,
                                                  CallbackInfoReturnable<RenderLayer> cir) {
        if (!(state instanceof PlayerEntityRenderState playerState)) return;
        if (Vesence.get == null || Vesence.get.manager == null) return;
        Chams chams = Vesence.get.manager.get(Chams.class);
        if (chams == null || !chams.enable) return;
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.world == null
                || !(client.world.getEntityById(playerState.id) instanceof PlayerEntity player)) return;
        if (chams.shouldHideBaseModel(player)) cir.setReturnValue(null);
    }
}
