package realclient.mixin;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.feature.ArmorFeatureRenderer;
import net.minecraft.client.render.entity.state.BipedEntityRenderState;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.client.util.math.MatrixStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import realclient.cosmetics.CosmeticItem;
import realclient.cosmetics.Cosmetics;

@Mixin(ArmorFeatureRenderer.class)
public class CosmeticArmorMixin {
    @Inject(method = "render(Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;ILnet/minecraft/client/render/entity/state/BipedEntityRenderState;FF)V",
            at = @At("HEAD"), cancellable = true)
    private void realclient$noArmorOnCharacter(MatrixStack matrices, OrderedRenderCommandQueue queue, int light,
                                            BipedEntityRenderState state, float limbAngle, float limbDistance, CallbackInfo ci) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || !(state instanceof PlayerEntityRenderState player) || player.id != client.player.getId()) return;
        CosmeticItem character = Cosmetics.active("character");
        if (character != null) ci.cancel();
    }
}
