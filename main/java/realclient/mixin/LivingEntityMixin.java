package realclient.mixin;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectUtil;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.client.MinecraftClient;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import realclient.RealClient;
import realclient.event.EventManager;
import realclient.event.render.SwingDurationEvent;
import realclient.event.player.EventJump;
import realclient.event.player.EventOnTravelPost;
import realclient.mixin.newreleon.DeltaLivingEntityGravityInvoker;
import realclient.mixin.newreleon.DeltaEntityMovementInvoker;
import realclient.module.impl.combat.newreleon.NEWAttackAura;


@Environment(EnvType.CLIENT)
@Mixin({ LivingEntity.class })
public abstract class LivingEntityMixin {
   @Unique
   private final MinecraftClient client = MinecraftClient.getInstance();
   @Unique
   private static int jumpTicks = 0;

   @Shadow
   public abstract boolean hasStatusEffect(RegistryEntry<StatusEffect> var1);

   @Shadow
   @Nullable
   public abstract StatusEffectInstance getStatusEffect(RegistryEntry<StatusEffect> var1);

   @Inject(method = { "jump" }, at = { @At("HEAD") })
   public void jumpYo(CallbackInfo ci) {
      LivingEntity self = (LivingEntity) (Object) this;
      if (self instanceof ClientPlayerEntity) {
         EventManager.call(new EventJump());
      }
   }

    @Inject(method = { "getHandSwingDuration" }, at = { @At("HEAD") }, cancellable = true)
    private void swingProgressHook(CallbackInfoReturnable<Integer> cir) {
        if (!RealClient.isModInitialized()) return;

        MinecraftClient localClient = MinecraftClient.getInstance();
        if (localClient == null || localClient.player == null) return;

        LivingEntity self = (LivingEntity) (Object) this;
        if (self != localClient.player) return;

        SwingDurationEvent event = new SwingDurationEvent();
        EventManager.call(event);

        if (event.isCancelled()) {
            float duration = event.getAnimation();
            StatusEffectInstance haste = self.getStatusEffect(StatusEffects.HASTE);
            StatusEffectInstance fatigue = self.getStatusEffect(StatusEffects.MINING_FATIGUE);
            if (haste != null) {
                duration *= 6.0F - (1.0F + haste.getAmplifier());
            } else if (fatigue != null) {
                duration *= 6.0F + (1.0F + fatigue.getAmplifier()) * 2.0F;
            } else {
                duration *= 6.0F;
            }
            cir.setReturnValue(Math.max(1, Math.round(duration)));
        }
    }

    @ModifyConstant(method = { "tickMovement" }, constant = { @Constant(intValue = 10) })
    private int modifyJumpTicks(int original) {
        return original;
    }

    @Inject(method = { "pushAwayFrom" }, at = { @At("HEAD") }, cancellable = true)
    private void onPushAwayFrom(Entity entity, CallbackInfo ci) {
        if (!RealClient.isModInitialized()) return;

        LivingEntity self = (LivingEntity) (Object) this;
        if (!(self instanceof ClientPlayerEntity)) return;

        realclient.module.impl.movement.NoPush noPush = realclient.module.impl.movement.NoPush.getInstance();
        if (noPush == null || !noPush.enable) return;

        if (entity instanceof PlayerEntity && noPush.shouldIgnorePlayers()) {
            ci.cancel();
            return;
        }

        if (entity instanceof net.minecraft.entity.projectile.FishingBobberEntity && noPush.shouldIgnoreFishing()) {
            ci.cancel();
        }
    }

    @Inject(method = "calcGlidingVelocity", at = @At("RETURN"), cancellable = true)
    private void onCalcGlidingVelocity(Vec3d oldVelocity, CallbackInfoReturnable<Vec3d> cir) {
        if (!RealClient.isModInitialized()) return;
        // Only the local player, vanilla result passed through untouched: extra drag here
        // (and the old re-application in travel) desynced the client and flagged all elytra flight.
        if (!((Object) this instanceof ClientPlayerEntity)) return;

        EventOnTravelPost event = new EventOnTravelPost(cir.getReturnValue());
        EventManager.call(event);
        cir.setReturnValue(event.getOldVelocity());
    }

    @Inject(method = "travelMidAir", at = @At("TAIL"))
    private void realclient$deltaCritWillLand(Vec3d movementInput, CallbackInfo ci) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (!(self instanceof ClientPlayerEntity player)) {
            return;
        }
        NEWAttackAura aura = NEWAttackAura.getInstance();
        if (aura == null || !aura.isEnabled() || !aura.isDeltaCritPath()) {
            return;
        }
        double gravity = ((DeltaLivingEntityGravityInvoker) self).deltaCrit$invokeGetGravity();
        double predictedNextY = (self.getVelocity().y - gravity) * 0.98D;
        Vec3d attempted = new Vec3d(0.0D, predictedNextY, 0.0D);
        Vec3d allowed = ((DeltaEntityMovementInvoker) self)
                .deltaCrit$invokeAdjustMovementForCollisions(attempted);
        aura.updateDeltaWillLand(predictedNextY < 0.0D && allowed.y != predictedNextY);
    }
}
