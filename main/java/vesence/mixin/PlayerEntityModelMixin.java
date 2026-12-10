package vesence.mixin;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.MathHelper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import vesence.Vesence;
import vesence.access.ICustomModelRenderState;
import vesence.module.impl.visuals.Attributes;
import vesence.remote.ClickGuiPresenceService;
import vesence.remote.ClickGuiPresenceService.GuiSnapshot;
import vesence.remote.RemoteClickGuiWorldRenderer;
import vesence.remote.RemoteClickGuiWorldRenderer.TapState;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Mixin(PlayerEntityModel.class)
public abstract class PlayerEntityModelMixin {

    private static final Map<UUID, float[]> VESENCE$CURSOR_HEAD =
            new ConcurrentHashMap<>();

    @Inject(method = "setAngles(Lnet/minecraft/client/render/entity/state/PlayerEntityRenderState;)V", at = @At("TAIL"))
    private void vesence$applyNarutoRunPose(PlayerEntityRenderState state, CallbackInfo ci) {
        PlayerEntityModel model = (PlayerEntityModel) (Object) this;
        if (((ICustomModelRenderState) (Object) state).vesence$isTargetHudHeadOnly()) {
            model.setVisible(false);
            model.head.visible = true;
            model.hat.visible = true;
            return;
        }

        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null || client.player == null || client.world == null) return;
        if (!(client.world.getEntityById(state.id) instanceof PlayerEntity renderedPlayer)) return;

        GuiSnapshot gui = ClickGuiPresenceService.getInstance().snapshotFor(renderedPlayer);
        if (gui != null && RemoteClickGuiWorldRenderer.getInstance().panelFor(renderedPlayer) != null
                && !renderedPlayer.isSwimming() && !renderedPlayer.isGliding()
                && !renderedPlayer.isUsingItem()) {
            float blend = gui.visibility(System.currentTimeMillis());
            blend = blend * blend * (3.0F - 2.0F * blend);
            float tickDelta = client.getRenderTickCounter().getTickProgress(false);
            float breathing = MathHelper.sin((renderedPlayer.age + tickDelta) * 0.12F) * 0.025F;

            float rightPitch = -0.88F + breathing;
            float rightYaw = 0.34F;
            TapState tap = RemoteClickGuiWorldRenderer.getInstance().tapStateFor(renderedPlayer);
            if (tap.press() > 0.001F) {

                float press = tap.press();
                float targetPitch = -1.48F + MathHelper.clamp(tap.pointerY(), 0.0F, 1.0F) * 0.82F;
                rightPitch = MathHelper.lerp(press, rightPitch, targetPitch);
                float panelX = (MathHelper.clamp(tap.pointerX(), 0.0F, 1.0F) - 0.5F) * 1.62F;
                rightYaw = MathHelper.clamp(-(panelX + 0.31F) / 0.78F, -0.95F, 0.75F);
            }
            model.rightArm.pitch = MathHelper.lerp(blend, model.rightArm.pitch, rightPitch);
            model.leftArm.pitch = MathHelper.lerp(blend, model.leftArm.pitch, -0.88F - breathing);
            model.rightArm.yaw = MathHelper.lerp(blend, model.rightArm.yaw, rightYaw);
            model.leftArm.yaw = MathHelper.lerp(blend, model.leftArm.yaw, -0.34F);
            model.rightArm.roll = MathHelper.lerp(blend, model.rightArm.roll, 0.10F);
            model.leftArm.roll = MathHelper.lerp(blend, model.leftArm.roll, -0.10F);

            float pointerX = MathHelper.clamp(tap.pointerX(), 0.0F, 1.0F);
            float pointerY = MathHelper.clamp(tap.pointerY(), 0.0F, 1.0F);

            float targetHeadYaw = (0.5F - pointerX) * 0.34F;
            float targetHeadPitch = 0.05F + pointerY * 0.16F;
            float[] tracked = VESENCE$CURSOR_HEAD.computeIfAbsent(
                    renderedPlayer.getUuid(), ignored ->
                            new float[]{targetHeadYaw, targetHeadPitch});
            tracked[0] += (targetHeadYaw - tracked[0]) * 0.20F;
            tracked[1] += (targetHeadPitch - tracked[1]) * 0.20F;
            float headBlend = blend * 0.72F;
            model.head.yaw = MathHelper.lerp(headBlend, model.head.yaw, tracked[0]);
            model.head.pitch = MathHelper.lerp(headBlend, model.head.pitch, tracked[1]);
            model.head.roll = MathHelper.lerp(blend, model.head.roll, 0.0F);
            model.hat.yaw = model.head.yaw;
            model.hat.pitch = model.head.pitch;
            model.hat.roll = model.head.roll;
            if (VESENCE$CURSOR_HEAD.size() > 128) VESENCE$CURSOR_HEAD.clear();
            return;
        }

        if (state.id != client.player.getId()) return;
        if (!Vesence.isModInitialized() || Vesence.get == null || Vesence.get.manager == null) return;

        Attributes attributes = Vesence.get.manager.get(Attributes.class);
        if (attributes == null || !attributes.isNarutoActive()) return;

        PlayerEntity self = client.player;

        if (client.options.getPerspective().isFirstPerson()) return;
        if (self.isSwimming() || self.isGliding() || self.isUsingItem() || self.isSneaking()) return;

        float speed = (float) self.getVelocity().horizontalLength();
        float run = MathHelper.clamp(speed * 10.0F, 0.0F, 1.0F);
        if (run < 0.10F) return;

        float blend = MathHelper.clamp((run - 0.10F) / 0.40F, 0.0F, 1.0F);
        blend = blend * blend * (3.0F - 2.0F * blend);

        float tickDelta = client.getRenderTickCounter().getTickProgress(false);
        float tt = (self.age + tickDelta) * 0.6F;
        float swing = MathHelper.cos(tt) * 0.14F * blend;

        model.rightArm.pitch = MathHelper.lerp(blend, model.rightArm.pitch, 1.25F + swing);
        model.leftArm.pitch = MathHelper.lerp(blend, model.leftArm.pitch, 1.25F + swing);
        model.rightArm.roll = MathHelper.lerp(blend, model.rightArm.roll, 0.45F);
        model.leftArm.roll = MathHelper.lerp(blend, model.leftArm.roll, -0.45F);
        model.rightArm.yaw = model.rightArm.yaw + 0.08F * blend;
        model.leftArm.yaw = model.leftArm.yaw - 0.08F * blend;

        model.head.pitch = model.head.pitch - 0.12F * blend;
    }

}
