package vesence.mixin;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.feature.HeldItemFeatureRenderer;
import net.minecraft.client.render.entity.state.ArmedEntityRenderState;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import vesence.Vesence;
import vesence.module.impl.visuals.Chams;
import vesence.module.impl.visuals.CustomModels;
import vesence.module.impl.visuals.SillyCatModel;
import vesence.remote.ClickGuiPresenceService;
import vesence.remote.RemoteClickGuiWorldRenderer;

@Mixin(HeldItemFeatureRenderer.class)
public class ChamsFeatureRendererMixin {
    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void vesence$hideChamsHeldItems(MatrixStack matrices, OrderedRenderCommandQueue queue, int light,
                                             ArmedEntityRenderState state, float limbAngle, float limbDistance,
                                             CallbackInfo ci) {
        if (!(state instanceof PlayerEntityRenderState playerState) || Vesence.get == null || Vesence.get.manager == null) return;
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.world != null
                && client.world.getEntityById(playerState.id) instanceof PlayerEntity guiPlayer
                && ClickGuiPresenceService.getInstance().snapshotFor(guiPlayer) != null
                && RemoteClickGuiWorldRenderer.getInstance().panelFor(guiPlayer) != null) {

            ci.cancel();
            return;
        }
        if (CustomModels.shouldRender(playerState)) {
            AbstractClientPlayerEntity customPlayer = CustomModels.resolvePlayer(playerState);
            if (customPlayer == null) return;
            Chams chams = Vesence.get.manager.get(Chams.class);
            if (chams == null || !chams.shouldHideItemsAndCape(customPlayer)) {
                SillyCatModel.renderHeldItems(matrices, queue, light, playerState);
            }
            ci.cancel();
            return;
        }
        Chams chams = Vesence.get.manager.get(Chams.class);
        if (chams == null || !chams.enable || !chams.hideItemsAndCape.get()) return;
        if (client.world == null || !(client.world.getEntityById(playerState.id) instanceof PlayerEntity player)) return;
        if (chams.shouldHideItemsAndCape(player)) {
            ci.cancel();
        }
    }
}
