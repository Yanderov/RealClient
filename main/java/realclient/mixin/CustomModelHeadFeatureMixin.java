package realclient.mixin;

import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.feature.HeadFeatureRenderer;
import net.minecraft.client.render.entity.state.LivingEntityRenderState;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.EquipmentSlot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import realclient.module.impl.visuals.CustomModels;

/** Whatever is worn on the head (helmets, skulls, pumpkins, custom items) is hidden on the custom model when "Helmet" is chosen. */
@Mixin(HeadFeatureRenderer.class)
public class CustomModelHeadFeatureMixin {
    @Inject(method = "render(Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;ILnet/minecraft/client/render/entity/state/LivingEntityRenderState;FF)V",
            at = @At("HEAD"), cancellable = true, require = 0)
    private void realclient$hideHeadOnCustomModel(MatrixStack matrices, OrderedRenderCommandQueue queue, int light,
                                               LivingEntityRenderState state, float limbAngle, float limbDistance,
                                               CallbackInfo ci) {
        if (state instanceof PlayerEntityRenderState playerState
                && CustomModels.shouldRender(playerState)
                && CustomModels.hidesArmor(EquipmentSlot.HEAD)) {
            ci.cancel();
        }
    }
}
