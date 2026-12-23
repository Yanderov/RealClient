package realclient.mixin;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import realclient.cosmetics.Cosmetics;

/** A cosmetic character replaces the local player's body. */
@Mixin(PlayerEntityModel.class)
public class CosmeticPlayerModelMixin {
    @Unique
    private boolean realclient$hidden;

    @Inject(method = "setAngles(Lnet/minecraft/client/render/entity/state/PlayerEntityRenderState;)V", at = @At("TAIL"))
    private void realclient$hideForCharacter(PlayerEntityRenderState state, CallbackInfo ci) {
        MinecraftClient client = MinecraftClient.getInstance();
        boolean hide = client.player != null && state.id == client.player.getId() && Cosmetics.active("character") != null;
        if (!hide && !this.realclient$hidden) return;
        PlayerEntityModel model = (PlayerEntityModel) (Object) this;
        ModelPart[] parts = {model.head, model.body, model.rightArm, model.leftArm, model.rightLeg, model.leftLeg};
        // the outer layer parts are children of these, so they go with them
        for (ModelPart part : parts) part.visible = !hide;
        this.realclient$hidden = hide;
    }
}
