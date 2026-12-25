package realclient.mixin;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.block.BlockState;
import net.minecraft.client.gui.hud.InGameOverlayRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import realclient.RealClient;
import realclient.module.impl.visuals.CameraClip;
import realclient.module.impl.visuals.NoRender;

@Environment(EnvType.CLIENT)
@Mixin(InGameOverlayRenderer.class)
public class InGameOverlayRendererMixin {

    @Inject(method = "renderFireOverlay", at = @At("HEAD"), cancellable = true)
    private static void onRenderFireOverlay(CallbackInfo ci) {
        NoRender nr = RealClient.get.manager.get(NoRender.class);
        if (nr == null || !nr.enable) return;
        if (NoRender.elements.get("Fire Overlay")) {
            ci.cancel();
            return;
        }

        net.minecraft.client.MinecraftClient client = net.minecraft.client.MinecraftClient.getInstance();
        if (NoRender.elements.get("Lava Overlay")
                && client.player != null && client.player.isInLava()) {
            ci.cancel();
        }
    }

    @Inject(method = "renderUnderwaterOverlay", at = @At("HEAD"), cancellable = true)
    private static void realclient$onRenderUnderwaterOverlay(CallbackInfo ci) {
        NoRender nr = RealClient.get.manager.get(NoRender.class);
        if (nr != null && nr.enable && NoRender.elements.get("Water Overlay")) {
            ci.cancel();
        }
    }

    @Inject(method = "renderInWallOverlay", at = @At("HEAD"), cancellable = true)
    private static void realclient$onRenderInWallOverlay(CallbackInfo ci) {
        NoRender nr = RealClient.get.manager.get(NoRender.class);
        if (nr != null && nr.enable && NoRender.elements.get("Block Overlay")) {
            ci.cancel();
        }
    }

    @Inject(method = "getInWallBlockState", at = @At("HEAD"), cancellable = true, require = 0, expect = 0)
    private static void realclient$noInWallOverlay(CallbackInfoReturnable<BlockState> cir) {
        if (CameraClip.isActive()) {
            cir.setReturnValue(null);
        }
    }
}
