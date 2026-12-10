package vesence.mixin;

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
import vesence.module.impl.visuals.Animations;
import vesence.utils.render.math.animation.AnimationUtils;

@Environment(EnvType.CLIENT)
@Mixin(PlayerListHud.class)
public abstract class PlayerListHudAnimationMixin {

    @Unique
    private boolean vesence$pushed;

    @Inject(
            method = "render(Lnet/minecraft/client/gui/DrawContext;ILnet/minecraft/scoreboard/Scoreboard;Lnet/minecraft/scoreboard/ScoreboardObjective;)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void vesence$onRenderHead(DrawContext context, int scaledWindowWidth,
                                      net.minecraft.scoreboard.Scoreboard scoreboard,
                                      net.minecraft.scoreboard.ScoreboardObjective objective,
                                      CallbackInfo ci) {
        if (vesence.module.impl.visuals.CustomTab.isActive()) {
            // Custom Tab draws the list itself (in the client HUD pass); vanilla only tells us it should be shown
            vesence.module.impl.visuals.CustomTab.markShown((PlayerListHud) (Object) this);
            vesence$pushed = false;
            ci.cancel();
            return;
        }
        Animations animations = Animations.getInstance();
        if (animations == null || !animations.isPlayerListEnabled()) {
            vesence$pushed = false;
            return;
        }

        AnimationUtils anim = animations.playerListAnim();
        anim.update(1.0f);
        float slideProgress = anim.getValue();

        if (slideProgress >= 0.999f) {
            vesence$pushed = false;
            return;
        }

        float slideDistance = MinecraftClient.getInstance().getWindow().getScaledHeight();

        Matrix3x2fStack matrices = context.getMatrices();
        matrices.pushMatrix();
        matrices.translate(0.0F, -(1.0F - slideProgress) * slideDistance);
        vesence$pushed = true;
    }

    @Inject(
            method = "render(Lnet/minecraft/client/gui/DrawContext;ILnet/minecraft/scoreboard/Scoreboard;Lnet/minecraft/scoreboard/ScoreboardObjective;)V",
            at = @At("RETURN")
    )
    private void vesence$onRenderTail(DrawContext context, int scaledWindowWidth,
                                      net.minecraft.scoreboard.Scoreboard scoreboard,
                                      net.minecraft.scoreboard.ScoreboardObjective objective,
                                      CallbackInfo ci) {
        if (vesence$pushed) {
            context.getMatrices().popMatrix();
            vesence$pushed = false;
        }
    }

    @Inject(method = "setVisible", at = @At("HEAD"))
    private void vesence$onSetVisible(boolean visible, CallbackInfo ci) {
        Animations animations = Animations.getInstance();
        if (animations == null || !animations.isPlayerListEnabled()) return;
        if (!visible) {
            animations.playerListAnim().setValue(0.0F);
        }
    }
}
