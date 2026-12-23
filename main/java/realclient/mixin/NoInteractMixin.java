package realclient.mixin;

import net.minecraft.block.Block;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.network.ClientPlayerInteractionManager;
import net.minecraft.item.Items;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import realclient.RealClient;
import realclient.module.impl.player.NoInteract;

/**
 * NoInteract at the input level: cancelling the outgoing packet was too late for a held
 * player head — the client already predicted placement locally, so the sphere still
 * appeared. Returning FAIL here stops the use before anything is sent or predicted.
 */
@Mixin(ClientPlayerInteractionManager.class)
public abstract class NoInteractMixin {

    @Inject(method = "interactBlock", at = @At("HEAD"), cancellable = true)
    private void realclient$blockNoInteract(ClientPlayerEntity player, Hand hand, BlockHitResult hitResult,
                                         CallbackInfoReturnable<ActionResult> cir) {
        if (player == null || RealClient.get == null || RealClient.get.manager == null) return;
        NoInteract module = RealClient.get.manager.get(NoInteract.class);
        if (module == null || !module.enable) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.world == null) return;
        if (module.blocksHeldHead(player.getStackInHand(hand))) {
            cir.setReturnValue(ActionResult.FAIL);
            return;
        }
        Block block = mc.world.getBlockState(hitResult.getBlockPos()).getBlock();
        if (module.shouldBlock(block)) {
            cir.setReturnValue(ActionResult.FAIL);
        }
    }
}
