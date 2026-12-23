package realclient.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec2f;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import realclient.event.EventManager;
import realclient.event.impl.EventUpdate;
import realclient.event.player.EventMotion;
import realclient.event.player.SlowWalkingEvent;
import realclient.event.player.UsingItemEvent;
import realclient.utils.rotation.impl.FreeLookUtil;
import realclient.utils.inventory.ShulkerContentsCache;

@Environment(EnvType.CLIENT)
@Mixin({ ClientPlayerEntity.class })
public abstract class ClientPlayerEntityMixin {
   @Inject(method = { "tick" }, at = { @At("HEAD") })
   private void onTickHead(CallbackInfo ci) {
      EventManager.call(new EventUpdate());
   }

   @Inject(method = "dropSelectedItem", at = @At("HEAD"), cancellable = true)
   private void realclient$blockLockedSlotDrop(boolean entireStack, CallbackInfoReturnable<Boolean> cir) {
      // LockSlot: cancel before vanilla removes the stack from the inventory or sends
      // the drop packet, so a locked item can never leave - not even on the first press.
      try {
         if (realclient.module.impl.player.LockSlot.shouldCancelSelectedDrop()) {
            cir.setReturnValue(false);
         }
      } catch (Throwable ignored) {
      }
   }

   @Inject(method = "dropSelectedItem", at = @At("HEAD"))
   private void realclient$rememberDroppedShulker(boolean entireStack, CallbackInfoReturnable<Boolean> cir) {
      ClientPlayerEntity player = (ClientPlayerEntity) (Object) this;
      try {
         ShulkerContentsCache.rememberDrop(
                 player.getMainHandStack(), player.getEntityPos());
      } catch (LinkageError | RuntimeException ignored) {

      }
   }

   @Redirect(method = {
           "tickMovementInput" }, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/network/ClientPlayerEntity;getPitch()F"))
   private float redirectRenderPitchUpdate(ClientPlayerEntity instance) {
      return FreeLookUtil.active ? MinecraftClient.getInstance().gameRenderer.getCamera().getPitch()
              : instance.getPitch();
   }

   @ModifyExpressionValue(method = { "applyMovementSpeedFactors" }, at = {
           @At(value = "INVOKE", target = "Lnet/minecraft/client/network/ClientPlayerEntity;isUsingItem()Z") })
   private boolean usingItemHook(boolean original) {
      if (original) {
         UsingItemEvent event = new UsingItemEvent((byte) 1);
         EventManager.call(event);
         if (event.isCancelled()) {
            return false;
         }
      }

      return original;
   }

   @Redirect(method = {
           "tickMovementInput" }, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/network/ClientPlayerEntity;getYaw()F"))
   private float redirectRenderYawUpdate(ClientPlayerEntity instance) {
      return FreeLookUtil.active ? MinecraftClient.getInstance().gameRenderer.getCamera().getYaw() : instance.getYaw();
   }

   /** CrystalAura acts right before the movement packet (SantaClient order). */
   @Inject(method = { "sendMovementPackets" }, at = { @At("HEAD") })
   private void realclient$preMotion(CallbackInfo ci) {
      if (!realclient.bots.BotContext.swappedOnThisThread()) {
         realclient.module.impl.combat.CrystalAura.onPreMotion();
         EventManager.call(new realclient.event.player.EventPreMotion());
      }
   }

   /** Fired after the movement packet of this tick left. */
   @Inject(method = { "sendMovementPackets" }, at = { @At("TAIL") })
   private void realclient$postMotion(CallbackInfo ci) {
      EventManager.call(new realclient.event.player.EventPostMotion());
   }

   @Inject(method = { "tickMovement" }, at = { @At("HEAD") })
   private void onUpdateWalkingPlayer(CallbackInfo ci) {
      ClientPlayerEntity player = (ClientPlayerEntity) (Object) this;
      if (player != null) {
         Box axisalignedbb = player.getBoundingBox();
         EventMotion eventPre = new EventMotion(
                 player.getYaw(),
                 player.getPitch(),
                 player.getX(),
                 player.getY(),
                 player.getZ(),
                 player.isOnGround(),
                 axisalignedbb,
                 null);
         EventManager.call(eventPre);
         if (!eventPre.isCancelled()) {
            if (eventPre.getYaw() != player.getYaw() || eventPre.getPitch() != player.getPitch()) {
               player.setYaw(eventPre.getYaw());
               player.setPitch(eventPre.getPitch());
            }

            if (eventPre.getPosX() != player.getX() || eventPre.getPosY() != player.getY()
                    || eventPre.getPosZ() != player.getZ()) {
               player.refreshPositionAndAngles(eventPre.getPosX(), eventPre.getPosY(), eventPre.getPosZ(),
                       eventPre.getYaw(), eventPre.getPitch());
            }

            if (eventPre.isOnGround() != player.isOnGround()) {
               player.setOnGround(eventPre.isOnGround());
            }
         }
      }
   }

   @Redirect(method = {
           "applyMovementSpeedFactors" }, at = @At(value = "INVOKE", target = "Lnet/minecraft/util/math/Vec2f;multiply(F)Lnet/minecraft/util/math/Vec2f;", ordinal = 1))
   private Vec2f preventSlowdownMultiply(Vec2f vec, float multiplier) {
      ClientPlayerEntity player = (ClientPlayerEntity) (Object) this;
      if (multiplier == 0.2F && player.isUsingItem() && !player.hasVehicle()) {
         float moveForward = vec.y;
         float moveStrafe = vec.x;
         SlowWalkingEvent event = new SlowWalkingEvent(moveForward, moveStrafe);
         EventManager.call(event);
         event.hook();
         if (event.isCancelled()) {
            return vec;
         }
      }

      return vec.multiply(multiplier);
   }

   @Inject(method = "pushOutOfBlocks", at = @At("HEAD"), cancellable = true)
   private void onPushOutOfBlocks(double x, double z, CallbackInfo ci) {
      if (!realclient.RealClient.isModInitialized()) return;
      realclient.module.impl.movement.NoPush noPush = realclient.module.impl.movement.NoPush.getInstance();
      if (noPush != null && noPush.enable && noPush.shouldIgnoreBlocks()) {
         ci.cancel();
      }
   }

   @Unique
   private static float getMovementMultiplier(boolean positive, boolean negative) {
      if (positive == negative) {
         return 0.0F;
      } else {
         return positive ? 1.0F : -1.0F;
      }
   }
}
