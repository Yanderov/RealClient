package realclient.mixin.newreleon;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.render.entity.model.EntityModel;
import net.minecraft.client.render.entity.state.LivingEntityRenderState;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.MathHelper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import realclient.module.impl.combat.newreleon.aura.NEWAngleConnection;

@Mixin(LivingEntityRenderer.class)
public abstract class NEWLivingEntityRendererMixin<S extends LivingEntityRenderState,
        M extends EntityModel<? super S>> {
    @Inject(method = "updateRenderState(Lnet/minecraft/entity/LivingEntity;Lnet/minecraft/client/render/entity/state/LivingEntityRenderState;F)V",
            at = @At("TAIL"), require = 0)
    private void newreleon$state(LivingEntity entity, S state, float tickDelta, CallbackInfo ci) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || entity != client.player || client.currentScreen instanceof HandledScreen) return;
        NEWAngleConnection controller = NEWAngleConnection.INSTANCE;
        if (controller.getFakeAngle() != null) {
            float headYaw = MathHelper.lerpAngleDegrees(tickDelta,
                    controller.getPreviousFakeRotation().getYaw(), controller.getFakeRotation().getYaw());
            float pitch = MathHelper.clamp(MathHelper.lerp(tickDelta,
                    controller.getPreviousFakeRotation().getPitch(), controller.getFakeRotation().getPitch()), -90.0F, 90.0F);
            float bodyYaw = MathHelper.lerpAngleDegrees(tickDelta,
                    controller.getPreviousFakeBodyYaw(), controller.getFakeBodyYaw());
            float diff = MathHelper.wrapDegrees(headYaw - bodyYaw);
            if (Math.abs(diff) > 52.0F) bodyYaw = headYaw - (float) MathHelper.sign(diff) * 52.0F;
            state.bodyYaw = bodyYaw;
            state.relativeHeadYaw = MathHelper.clamp(MathHelper.wrapDegrees(headYaw - bodyYaw), -52.0F, 52.0F);
            state.pitch = pitch;
        } else if (controller.getCurrentAngle() != null) {
            float headYaw = MathHelper.lerpAngleDegrees(tickDelta,
                    controller.getPreviousRotation().getYaw(), controller.getRotation().getYaw());
            state.relativeHeadYaw = MathHelper.clamp(MathHelper.wrapDegrees(headYaw - state.bodyYaw), -52.0F, 52.0F);
            state.pitch = MathHelper.clamp(MathHelper.lerp(tickDelta,
                    controller.getPreviousRotation().getPitch(), controller.getRotation().getPitch()), -90.0F, 90.0F);
        }
    }
}
