package vesence.mixin;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.client.network.ClientPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import vesence.Vesence;

@Environment(EnvType.CLIENT)
@Mixin({PlayerEntity.class})
public abstract class PlayerEntityMixin {
   /** Zenith modules (CrystalAura) watch every player swinging at an entity. */
   @Inject(method = {"attack(Lnet/minecraft/entity/Entity;)V"}, at = {@At("HEAD")})
   private void vesence$beforeAttack(net.minecraft.entity.Entity target, org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
      if (!Vesence.isModInitialized()) return;
      net.minecraft.client.MinecraftClient client = net.minecraft.client.MinecraftClient.getInstance();
      if ((Object) this != client.player || !client.isOnThread()) return;
      vesence.event.EventManager.call(new vesence.zenith.event.ZPlayerAttackEvent((PlayerEntity) (Object) this, target));
   }

   /** Entity attack finished (used by CrystalOptimizer to drop the hit crystal client-side at once). */
   @Inject(method = {"attack(Lnet/minecraft/entity/Entity;)V"}, at = {@At("RETURN")})
   private void vesence$afterAttack(net.minecraft.entity.Entity target, org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
      if (!Vesence.isModInitialized()) return;
      if ((Object) this != net.minecraft.client.MinecraftClient.getInstance().player) return;
      vesence.module.impl.misc.CrystalOptimizer.onAttack(target);
   }

   /** Zenith FastBreak air mode: mining is faster by the configured multiplier. */
   @Inject(method = { "getBlockBreakingSpeed" }, at = { @At("RETURN") }, cancellable = true)
   private void vesence$fastBreakAirMultiplier(net.minecraft.block.BlockState state,
                                               CallbackInfoReturnable<Float> cir) {
      if (!Vesence.isModInitialized()) return;
      net.minecraft.client.MinecraftClient client = net.minecraft.client.MinecraftClient.getInstance();
      if ((Object) this != client.player || Vesence.get == null || Vesence.get.manager == null) return;
      vesence.module.impl.misc.FastBreak fastBreak =
              Vesence.get.manager.get(vesence.module.impl.misc.FastBreak.class);
      if (fastBreak == null || !fastBreak.airMode()) return;
      cir.setReturnValue(cir.getReturnValueF() / fastBreak.airMultiplier());
   }

   @Inject(method = { "isPushedByFluids" }, at = { @At("HEAD") }, cancellable = true)
   private void onIsPushedByFluids(CallbackInfoReturnable<Boolean> cir) {
      if (!Vesence.isModInitialized()) return;

      PlayerEntity self = (PlayerEntity) (Object) this;
      if (!(self instanceof ClientPlayerEntity)) return;

      vesence.module.impl.movement.NoPush noPush = vesence.module.impl.movement.NoPush.getInstance();
      if (noPush == null || !noPush.enable) return;

      if (noPush.shouldIgnoreWater()) {
         cir.setReturnValue(false);
      }
   }
}
