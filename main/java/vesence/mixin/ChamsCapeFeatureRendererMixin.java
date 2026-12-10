package vesence.mixin;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.feature.CapeFeatureRenderer;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import vesence.Vesence;
import vesence.module.impl.visuals.Attributes;
import vesence.module.impl.visuals.Chams;
import vesence.module.impl.visuals.CustomModels;
import vesence.module.impl.visuals.Cape;
import vesence.module.impl.visuals.ShaderESP;
import vesence.renderengine.EntityFramebufferCaptureManager;
import vesence.utils.render.cape.WaveyCapeRenderer;

@Mixin(CapeFeatureRenderer.class)
public class ChamsCapeFeatureRendererMixin {
    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void vesence$hideChamsCape(MatrixStack matrices, OrderedRenderCommandQueue queue, int light,
                                        PlayerEntityRenderState state, float limbAngle, float limbDistance,
                                        CallbackInfo ci) {

        if (ShaderESP.isRenderingShaderPass() || EntityFramebufferCaptureManager.isAnyCaptureActive()) {
            ci.cancel();
            return;
        }
        if (Vesence.get == null || Vesence.get.manager == null) return;

        if (CustomModels.shouldRender(state)) {
            ci.cancel();
            return;
        }
        MinecraftClient client = MinecraftClient.getInstance();
        Chams chams = Vesence.get.manager.get(Chams.class);
        Attributes attributes = Vesence.get.manager.get(Attributes.class);
        boolean chamsActive = chams != null && chams.enable && chams.hideItemsAndCape.get();
        boolean localBackItems = attributes != null && attributes.enable
                && client.player != null && state.id == client.player.getId()
                && attributes.hasBackAttributeEnabled();
        if (localBackItems) {
            ci.cancel();
            return;
        }
        if (client.world == null || !(client.world.getEntityById(state.id) instanceof PlayerEntity player)) return;
        if (chamsActive && chams.shouldHideItemsAndCape(player)) {
            ci.cancel();
            return;
        }

        Cape cape = Vesence.get.manager.get(Cape.class);
        if (cape != null && cape.enable && player instanceof AbstractClientPlayerEntity clientPlayer
                && cape.shouldRenderFor(clientPlayer)
                && WaveyCapeRenderer.submit(matrices, queue, light, state, clientPlayer)) {
            ci.cancel();
        }
    }
}
