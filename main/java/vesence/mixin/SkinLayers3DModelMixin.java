package vesence.mixin;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import vesence.Vesence;
import vesence.module.impl.visuals.SkinLayers3D;

@Mixin(PlayerEntityModel.class)
public abstract class SkinLayers3DModelMixin {
    @Inject(method = "setAngles(Lnet/minecraft/client/render/entity/state/PlayerEntityRenderState;)V", at = @At("TAIL"))
    private void vesence$hideFlatSkinLayer(PlayerEntityRenderState state, CallbackInfo ci) {
        if (Vesence.get == null || Vesence.get.manager == null) return;
        SkinLayers3D module = Vesence.get.manager.get(SkinLayers3D.class);
        if (module == null || !module.enable || !module.hideOriginal.get()) return;
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.world == null
                || !(client.world.getEntityById(state.id) instanceof AbstractClientPlayerEntity player)
                || !module.shouldRenderFor(player)) return;
        PlayerEntityModel model = (PlayerEntityModel) (Object) this;
        model.hat.visible = false;
        model.jacket.visible = false;
        model.leftSleeve.visible = false;
        model.rightSleeve.visible = false;
        model.leftPants.visible = false;
        model.rightPants.visible = false;
    }
}
