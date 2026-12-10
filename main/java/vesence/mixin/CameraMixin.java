package vesence.mixin;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.entity.Entity;
import net.minecraft.world.World;
import net.minecraft.client.render.Camera;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import vesence.event.EventManager;
import vesence.event.player.EventRotation;
import vesence.module.impl.movement.FreecamState;
import vesence.module.impl.visuals.InterpolateF5;
import vesence.module.impl.visuals.AfkScreen;

@Environment(EnvType.CLIENT)
@Mixin({Camera.class})
public abstract class CameraMixin {
   @Unique
   private EventRotation rotationEvent;
   @Unique
   private float originalYaw;
   @Unique
   private float originalPitch;
   @Unique
   private float vesence$currentTickProgress;

   @Shadow
   protected abstract void setRotation(float var1, float var2);

   @Shadow
   protected abstract void setPos(Vec3d var1);

   @Shadow
   protected abstract void moveBy(float surge, float heave, float sway);

   @Shadow
   private boolean thirdPerson;

   @Inject(
      method = {"update"},
      at = {@At("HEAD")}
   )
   private void onUpdateHead(World area, Entity focusedEntity, boolean thirdPerson, boolean inverseView, float tickProgress, CallbackInfo ci) {
      this.vesence$currentTickProgress = tickProgress;
      if (focusedEntity != null) {
         this.originalYaw = focusedEntity.getYaw(tickProgress);
         this.originalPitch = focusedEntity.getPitch(tickProgress);
         this.rotationEvent = new EventRotation(this.originalYaw, this.originalPitch, tickProgress);
         EventManager.call(this.rotationEvent);
      } else {
         this.rotationEvent = null;
      }
   }

   @Redirect(
      method = {"update"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/client/render/Camera;setRotation(FF)V"
      )
   )
   private void redirectSetRotation(Camera instance, float yaw, float pitch) {

      if (AfkScreen.isAfkActive()) {
         this.setRotation(AfkScreen.getCameraYaw(), 15.0f);
         return;
      }
      if (this.rotationEvent == null
         || this.rotationEvent.getYaw() == this.originalYaw && this.rotationEvent.getPitch() == this.originalPitch) {
         this.setRotation(yaw, pitch);
      } else {
         this.setRotation(this.rotationEvent.getYaw(), this.rotationEvent.getPitch());
      }
   }

   @Inject(
      method = {"update"},
      at = {@At("RETURN")}
   )
   private void onUpdateReturn(World area, Entity focusedEntity, boolean thirdPerson, boolean inverseView, float tickProgress, CallbackInfo ci) {
      this.rotationEvent = null;
      boolean afkActive = AfkScreen.isAfkActive();
      if (!afkActive && FreecamState.pos != null) {
         Vec3d renderPos = FreecamState.prevPos != null
            ? FreecamState.prevPos.lerp(FreecamState.pos, tickProgress)
            : FreecamState.pos;
         this.setPos(renderPos);

         this.setRotation(FreecamState.yaw, FreecamState.pitch);

         this.thirdPerson = true;
      } else if (!afkActive && FreecamState.exiting && FreecamState.exitStartPos != null) {
         // dimasik FreeCam exit glide: ease-out cubic from the free camera back to the player camera, 380 ms
         float t = FreecamState.exitProgress();
         float e = FreecamState.easeOutCubic(t);
         Vec3d target = ((net.minecraft.client.render.Camera) (Object) this).getCameraPos();
         this.setPos(FreecamState.exitStartPos.lerp(target, e));
         float dyaw = net.minecraft.util.math.MathHelper.wrapDegrees(((net.minecraft.client.render.Camera) (Object) this).getYaw() - FreecamState.exitStartYaw);
         this.setRotation(FreecamState.exitStartYaw + dyaw * e,
                 net.minecraft.util.math.MathHelper.lerp(e, FreecamState.exitStartPitch, ((net.minecraft.client.render.Camera) (Object) this).getPitch()));
         if (t >= 1.0F) vesence.module.impl.movement.FreeCam.finishExit();
      }
      if (afkActive) {
         this.setRotation(AfkScreen.getCameraYaw(), 15.0f);
         this.thirdPerson = true;
      }
   }

   @ModifyArg(
      method = {"update"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/client/render/Camera;clipToSpace(F)F"
      )
   )
   private float vesence$modifyClipDistance(float distance) {
      if (!InterpolateF5.isActive()) return distance;
      InterpolateF5 module = InterpolateF5.getInstance();
      if (module == null) return distance;
      boolean thirdPerson = !net.minecraft.client.MinecraftClient.getInstance().options.getPerspective().isFirstPerson();
      if (!thirdPerson) return distance;
      return module.getInterpolatedDistance(this.vesence$currentTickProgress);
   }

   @Redirect(
      method = {"update"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/client/render/Camera;moveBy(FFF)V"
      )
   )
   private void vesence$redirectMoveBy(Camera instance, float surge, float heave, float sway) {
      float adjustedHeave = heave;
      if (InterpolateF5.isActive()) {
         InterpolateF5 module = InterpolateF5.getInstance();
         boolean thirdPerson = !net.minecraft.client.MinecraftClient.getInstance().options.getPerspective().isFirstPerson();
         if (module != null && thirdPerson) {
            adjustedHeave += module.getInterpolatedHeightOffset(this.vesence$currentTickProgress);
         }
      }
      this.moveBy(surge, adjustedHeave, sway);
   }
}
