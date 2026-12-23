package realclient.mixin;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import org.joml.Matrix3x2fStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import realclient.module.impl.visuals.Animations;
import realclient.utils.render.math.animation.AnimationUtils;

@Environment(EnvType.CLIENT)
@Mixin(HandledScreen.class)
public abstract class HandledScreenAnimationMixin {

    @Unique
    private boolean realclient$pushed;

    @Unique
    private boolean realclient$animEnabled() {
        Animations a = Animations.getInstance();
        return a != null && a.isInventoryEnabled();
    }

    @Inject(
            method = "renderBackground",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/screen/ingame/HandledScreen;drawBackground(Lnet/minecraft/client/gui/DrawContext;FII)V",
                    shift = At.Shift.BEFORE
            )
    )
    private void realclient$onBeforeDrawBackground(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        if (!realclient$animEnabled()) {
            realclient$pushed = false;
            return;
        }
        AnimationUtils anim = Animations.getInstance().inventoryOpenAnim();
        anim.update(1.0f);
        float v = anim.getValue();

        MinecraftClient mc = MinecraftClient.getInstance();
        float pivotX = mc.getWindow().getScaledWidth() / 2f;
        float pivotY = mc.getWindow().getScaledHeight() / 2f;

        Matrix3x2fStack matrices = context.getMatrices();
        matrices.pushMatrix();
        matrices.translate(pivotX, pivotY);
        matrices.scale(v, v);
        matrices.translate(-pivotX, -pivotY);
        realclient$pushed = true;
    }

    @Inject(method = "render", at = @At("RETURN"))
    private void realclient$onRenderReturn(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        if (realclient$pushed) {
            context.getMatrices().popMatrix();
            realclient$pushed = false;
        }
    }

    @Inject(method = "removed", at = @At("HEAD"))
    private void realclient$onRemoved(CallbackInfo ci) {
        Animations a = Animations.getInstance();
        if (a != null) {
            a.inventoryOpenAnim().setValue(0.5f);
        }
    }
}
