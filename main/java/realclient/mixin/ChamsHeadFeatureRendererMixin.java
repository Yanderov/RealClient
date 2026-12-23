package realclient.mixin;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.feature.HeadFeatureRenderer;
import net.minecraft.client.render.entity.state.LivingEntityRenderState;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import realclient.RealClient;
import realclient.module.impl.visuals.Chams;

@Mixin(HeadFeatureRenderer.class)
public class ChamsHeadFeatureRendererMixin {
    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void realclient$hideChamsHeadItem(MatrixStack matrices, OrderedRenderCommandQueue queue, int light,
                                            LivingEntityRenderState state, float limbAngle, float limbDistance,
                                            CallbackInfo ci) {
        if (!(state instanceof PlayerEntityRenderState playerState) || RealClient.get == null || RealClient.get.manager == null) return;
        Chams chams = RealClient.get.manager.get(Chams.class);
        if (chams == null || !chams.enable) return;
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.world == null || !(client.world.getEntityById(playerState.id) instanceof PlayerEntity player)) return;
        if (chams.shouldHideItemsAndCape(player)) ci.cancel();
    }
}
