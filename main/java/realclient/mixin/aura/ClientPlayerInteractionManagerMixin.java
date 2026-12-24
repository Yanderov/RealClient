package realclient.mixin.aura;

import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.network.ClientPlayerInteractionManager;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import realclient.module.impl.combat.aura.AttackAura;
import realclient.module.impl.combat.aura.CombatRuntime;
import realclient.module.impl.combat.aura.event.impl.AttackEvent;
import realclient.utils.player.ServerAssistUseGuard;

@Mixin(ClientPlayerInteractionManager.class)
public abstract class ClientPlayerInteractionManagerMixin {
    @Inject(method = "attackEntity", at = @At("HEAD"), cancellable = true)
    private void realclient$attack(PlayerEntity player, Entity target, CallbackInfo ci) {
        AttackEvent event = CombatRuntime.postEvent(new AttackEvent(target));
        if (event.isCancelled()) ci.cancel();
    }

    @Inject(method = "interactItem", at = @At("HEAD"), cancellable = true)
    private void realclient$item(PlayerEntity player, Hand hand, CallbackInfoReturnable<ActionResult> cir) {
        if (ServerAssistUseGuard.isActive()) return;
        AttackAura aura = AttackAura.getInstance();
        if (aura != null && aura.shouldCancelInteractItem(hand)) cir.setReturnValue(ActionResult.PASS);
    }

    @Inject(method = "interactBlock", at = @At("HEAD"), cancellable = true)
    private void realclient$block(ClientPlayerEntity player, Hand hand, BlockHitResult hit,
                                 CallbackInfoReturnable<ActionResult> cir) {
        AttackAura aura = AttackAura.getInstance();
        if (aura != null && aura.shouldCancelInteractBlock()) cir.setReturnValue(ActionResult.PASS);
    }

    @Inject(method = "interactEntity", at = @At("HEAD"), cancellable = true)
    private void realclient$entity(PlayerEntity player, Entity target, Hand hand,
                                  CallbackInfoReturnable<ActionResult> cir) {
        AttackAura aura = AttackAura.getInstance();
        if (aura != null && aura.shouldCancelEntityInteraction()) cir.setReturnValue(ActionResult.PASS);
    }
}
