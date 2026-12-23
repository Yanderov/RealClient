package realclient.mixin;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.PlayerListHud;
import org.joml.Matrix3x2fStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import realclient.module.impl.visuals.Animations;
import realclient.utils.render.math.animation.AnimationUtils;

@Environment(EnvType.CLIENT)
@Mixin(PlayerListHud.class)
public abstract class PlayerListHudAnimationMixin {

    @Unique
    private boolean realclient$pushed;

    @Inject(
            method = "render(Lnet/minecraft/client/gui/DrawContext;ILnet/minecraft/scoreboard/Scoreboard;Lnet/minecraft/scoreboard/ScoreboardObjective;)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void realclient$onRenderHead(DrawContext context, int scaledWindowWidth,
                                      net.minecraft.scoreboard.Scoreboard scoreboard,
                                      net.minecraft.scoreboard.ScoreboardObjective objective,
                                      CallbackInfo ci) {
        if (realclient.module.impl.visuals.CustomTab.isActive()) {
            // Custom Tab draws the list itself (in the client HUD pass); vanilla only tells us it should be shown
            realclient.module.impl.visuals.CustomTab.markShown((PlayerListHud) (Object) this);
            realclient$pushed = false;
            ci.cancel();
            return;
        }
        Animations animations = Animations.getInstance();
        if (animations == null || !animations.isPlayerListEnabled()) {
            realclient$pushed = false;
            return;
        }

        AnimationUtils anim = animations.playerListAnim();
        anim.update(1.0f);
        float slideProgress = anim.getValue();

        if (slideProgress >= 0.999f) {
            realclient$pushed = false;
            return;
        }

        float slideDistance = MinecraftClient.getInstance().getWindow().getScaledHeight();

        Matrix3x2fStack matrices = context.getMatrices();
        matrices.pushMatrix();
        matrices.translate(0.0F, -(1.0F - slideProgress) * slideDistance);
        realclient$pushed = true;
    }

    @Inject(
            method = "render(Lnet/minecraft/client/gui/DrawContext;ILnet/minecraft/scoreboard/Scoreboard;Lnet/minecraft/scoreboard/ScoreboardObjective;)V",
            at = @At("RETURN")
    )
    private void realclient$onRenderTail(DrawContext context, int scaledWindowWidth,
                                      net.minecraft.scoreboard.Scoreboard scoreboard,
                                      net.minecraft.scoreboard.ScoreboardObjective objective,
                                      CallbackInfo ci) {
        if (realclient$pushed) {
            context.getMatrices().popMatrix();
            realclient$pushed = false;
        }
    }

    @Inject(method = "setVisible", at = @At("HEAD"))
    private void realclient$onSetVisible(boolean visible, CallbackInfo ci) {
        Animations animations = Animations.getInstance();
        if (animations == null || !animations.isPlayerListEnabled()) return;
        if (!visible) {
            animations.playerListAnim().setValue(0.0F);
        }
    }
}
