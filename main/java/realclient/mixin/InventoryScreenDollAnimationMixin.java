package realclient.mixin;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;
import realclient.access.ICustomModelRenderState;
import realclient.module.impl.visuals.Animations;
import realclient.module.impl.visuals.CustomModels;
import realclient.module.impl.visuals.elements.TargetInfoElement;
import realclient.utils.render.math.animation.AnimationUtils;

@Environment(EnvType.CLIENT)
@Mixin(InventoryScreen.class)
public abstract class InventoryScreenDollAnimationMixin {
    private static final float SILLY_CAT_PREVIEW_SCALE = 32F / 39F;

    @ModifyArgs(
            method = "drawEntity(Lnet/minecraft/client/gui/DrawContext;IIIIIFFFLnet/minecraft/entity/LivingEntity;)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/DrawContext;addEntity(Lnet/minecraft/client/render/entity/state/EntityRenderState;FLorg/joml/Vector3f;Lorg/joml/Quaternionf;Lorg/joml/Quaternionf;IIII)V"
            )
    )
    private static void realclient$scaleDoll(Args args) {

        if (TargetInfoElement.isTargetPreviewRender()) {
            return;
        }

        boolean customPreview = false;
        Object renderState = args.get(0);
        if (renderState instanceof PlayerEntityRenderState playerState) {
            ((ICustomModelRenderState) (Object) playerState).realclient$setInventoryPreview(true);
            customPreview = CustomModels.shouldRender(playerState);
        }

        float previewScale = customPreview ? SILLY_CAT_PREVIEW_SCALE : 1F;
        Animations a = Animations.getInstance();
        float v = 1F;
        if (a != null && a.isInventoryEnabled()) {
            AnimationUtils anim = a.inventoryOpenAnim();
            v = anim.getValue();
        }

        float size = (float) args.get(1);
        args.set(1, size * previewScale * v);

        if (Math.abs(v - 1.0f) < 1.0E-4f) return;

        MinecraftClient mc = MinecraftClient.getInstance();
        float pivotX = mc.getWindow().getScaledWidth() / 2f;
        float pivotY = mc.getWindow().getScaledHeight() / 2f;

        int x1 = args.get(5);
        int y1 = args.get(6);
        int x2 = args.get(7);
        int y2 = args.get(8);

        args.set(5, (int) (pivotX + (x1 - pivotX) * v));
        args.set(6, (int) (pivotY + (y1 - pivotY) * v));
        args.set(7, (int) (pivotX + (x2 - pivotX) * v));
        args.set(8, (int) (pivotY + (y2 - pivotY) * v));
    }
}
