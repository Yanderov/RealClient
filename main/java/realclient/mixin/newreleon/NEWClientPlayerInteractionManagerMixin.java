package realclient.mixin.newreleon;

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
import realclient.module.impl.combat.newreleon.NEWAttackAura;
import realclient.module.impl.combat.newreleon.NEWCombatRuntime;
import realclient.module.impl.combat.newreleon.event.impl.NEWAttackEvent;
import realclient.utils.player.ServerAssistUseGuard;

@Mixin(ClientPlayerInteractionManager.class)
public abstract class NEWClientPlayerInteractionManagerMixin {
    @Inject(method = "attackEntity", at = @At("HEAD"), cancellable = true)
    private void newreleon$attack(PlayerEntity player, Entity target, CallbackInfo ci) {
        NEWAttackEvent event = NEWCombatRuntime.postEvent(new NEWAttackEvent(target));
        if (event.isCancelled()) ci.cancel();
    }

    @Inject(method = "interactItem", at = @At("HEAD"), cancellable = true)
    private void newreleon$item(PlayerEntity player, Hand hand, CallbackInfoReturnable<ActionResult> cir) {
        if (ServerAssistUseGuard.isActive()) return;
        NEWAttackAura aura = NEWAttackAura.getInstance();
        if (aura != null && aura.shouldCancelInteractItem(hand)) cir.setReturnValue(ActionResult.PASS);
    }

    @Inject(method = "interactBlock", at = @At("HEAD"), cancellable = true)
    private void newreleon$block(ClientPlayerEntity player, Hand hand, BlockHitResult hit,
                                 CallbackInfoReturnable<ActionResult> cir) {
        NEWAttackAura aura = NEWAttackAura.getInstance();
        if (aura != null && aura.shouldCancelInteractBlock()) cir.setReturnValue(ActionResult.PASS);
    }

    @Inject(method = "interactEntity", at = @At("HEAD"), cancellable = true)
    private void newreleon$entity(PlayerEntity player, Entity target, Hand hand,
                                  CallbackInfoReturnable<ActionResult> cir) {
        NEWAttackAura aura = NEWAttackAura.getInstance();
        if (aura != null && aura.shouldCancelEntityInteraction()) cir.setReturnValue(ActionResult.PASS);
    }
}
