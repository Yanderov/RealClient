package realclient.mixin;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.client.network.ClientPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import realclient.RealClient;

@Environment(EnvType.CLIENT)
@Mixin({PlayerEntity.class})
public abstract class PlayerEntityMixin {
   /** Zenith modules (CrystalAura) watch every player swinging at an entity. */
   @Inject(method = {"attack(Lnet/minecraft/entity/Entity;)V"}, at = {@At("HEAD")})
   private void realclient$beforeAttack(net.minecraft.entity.Entity target, org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
      if (!RealClient.isModInitialized()) return;
      net.minecraft.client.MinecraftClient client = net.minecraft.client.MinecraftClient.getInstance();
      if ((Object) this != client.player || !client.isOnThread()) return;
      realclient.event.EventManager.call(new realclient.zenith.event.ZPlayerAttackEvent((PlayerEntity) (Object) this, target));
   }

   /** Entity attack finished (used by CrystalOptimizer to drop the hit crystal client-side at once). */
   @Inject(method = {"attack(Lnet/minecraft/entity/Entity;)V"}, at = {@At("RETURN")})
   private void realclient$afterAttack(net.minecraft.entity.Entity target, org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
      if (!RealClient.isModInitialized()) return;
      if ((Object) this != net.minecraft.client.MinecraftClient.getInstance().player) return;
      realclient.module.impl.misc.CrystalOptimizer.onAttack(target);
   }

   @Inject(method = { "isPushedByFluids" }, at = { @At("HEAD") }, cancellable = true)
   private void onIsPushedByFluids(CallbackInfoReturnable<Boolean> cir) {
      if (!RealClient.isModInitialized()) return;

      PlayerEntity self = (PlayerEntity) (Object) this;
      if (!(self instanceof ClientPlayerEntity)) return;

      realclient.module.impl.movement.NoPush noPush = realclient.module.impl.movement.NoPush.getInstance();
      if (noPush == null || !noPush.enable) return;

      if (noPush.shouldIgnoreWater()) {
         cir.setReturnValue(false);
      }
   }
}
