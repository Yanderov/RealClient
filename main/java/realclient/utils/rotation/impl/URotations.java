package realclient.utils.rotation.impl;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import realclient.event.EventInit;
import realclient.event.lifecycle.ClientTickEvent;
import realclient.event.render.EventRender3D;
import realclient.utils.combat.GCDUtil;
import realclient.utils.rotation.Component;
import realclient.renderengine.utils.MathHelper;
import realclient.utils.player.PlayerUtil;

@Environment(EnvType.CLIENT)
public class URotations extends Component {
   public static RotationTask currentTask = RotationTask.IDLE;
   public static float currentYawSpeed;
   public static float currentPitchSpeed;
   public static float currentYawReturnSpeed;
   public static float currentPitchReturnSpeed;
   public static int currentPriority;
   public static int currentTimeout;
   public static int idleTicks;
   public static Rotation targetRotation;
   private static boolean deltaModeOneOwner;

   /**
    * Crutch for bot session switches: while true, foreground rotation writers are paused
    * so a bot does not snap its head to the previous session's aim target on switch.
    * Background sessions are never frozen (see {@link #frozenForForeground()}).
    */
   public static volatile boolean rotationFrozen;

   public static boolean frozenForForeground() {
      return rotationFrozen && !realclient.bots.BotContext.background();
   }

   public static boolean isRotating() {
      return !currentTask.equals(RotationTask.IDLE);
   }

   private void resetRotation() {
      Rotation targetRotation = new Rotation(FreeLookUtil.freeYaw, FreeLookUtil.freePitch);
      if (updateRotation(targetRotation, currentYawReturnSpeed, currentPitchReturnSpeed)) {
         this.stopRotation();
      }
   }

   @EventInit
   public void onEvent(EventRender3D event) {
      if (mc.player != null && isRotating()) {
         mc.player.bodyYaw = PlayerUtil.calculateCorrectYawOffset(mc.player.getYaw());
      }
   }

   @EventInit
   public void onEvent(ClientTickEvent event) {
      if (currentTask.equals(RotationTask.AIM) && idleTicks > currentTimeout) {
         currentTask = RotationTask.RESET;
      }

      if (currentTask.equals(RotationTask.RESET)) {
         this.resetRotation();
      }

      idleTicks++;
   }

   public static void update(
           Rotation target, float yawSpeed, float pitchSpeed, float yawReturnSpeed, float pitchReturnSpeed, int timeout,
           int priority, boolean clientRotation) {
      if (frozenForForeground()) return;
      if (currentPriority <= priority) {
         deltaModeOneOwner = false;
         if (currentTask.equals(RotationTask.IDLE) && !clientRotation) {
            FreeLookUtil.active = true;
         }

         currentYawSpeed = yawSpeed;
         currentPitchSpeed = pitchSpeed;
         currentYawReturnSpeed = yawReturnSpeed;
         currentPitchReturnSpeed = pitchReturnSpeed;
         currentTimeout = timeout;
         currentPriority = priority;
         currentTask = RotationTask.AIM;
         targetRotation = target;
         updateRotation(target, yawSpeed, pitchSpeed);
      }
   }

   public static void update(Rotation targetRotation, float turnSpeed, float returnSpeed, int timeout, int priority) {
      update(targetRotation, turnSpeed, turnSpeed, returnSpeed, returnSpeed, timeout, priority, false);
   }

   /** Delta RotationProcessor initial AIM turn, including its exact sensitivity quantizer. */
   public static void updateDeltaModeOne(Rotation target, int priority) {
      if (frozenForForeground()) return;
      if (mc.player == null || currentPriority > priority) return;
      if (currentTask.equals(RotationTask.IDLE)) {
         FreeLookUtil.freeYaw = mc.player.getYaw();
         FreeLookUtil.freePitch = mc.player.getPitch();
         FreeLookUtil.active = true;
      }
      currentYawSpeed = 180.0F;
      currentPitchSpeed = 180.0F;
      currentYawReturnSpeed = 180.0F;
      currentPitchReturnSpeed = 180.0F;
      currentTimeout = 9;
      currentPriority = priority;
      currentTask = RotationTask.AIM;
      deltaModeOneOwner = true;
      targetRotation = target;

      Rotation current = new Rotation(mc.player);
      float yawDelta = MathHelper.wrapDegrees(target.yaw - current.yaw);
      float pitchDelta = target.pitch - current.pitch;
      float totalDelta = Math.abs(yawDelta) + Math.abs(pitchDelta);
      float yawSpeed = totalDelta == 0.0F ? 0.0F : Math.abs(yawDelta / totalDelta) * 180.0F;
      float pitchSpeed = totalDelta == 0.0F ? 0.0F : Math.abs(pitchDelta / totalDelta) * 180.0F;
      float nextYaw = deltaSensitivityPatch(mc.player.getYaw(),
              mc.player.getYaw() + MathHelper.clamp(yawDelta, -yawSpeed, yawSpeed));
      float nextPitch = MathHelper.clamp(deltaSensitivityPatch(mc.player.getPitch(),
              mc.player.getPitch() + MathHelper.clamp(pitchDelta, -pitchSpeed, pitchSpeed)), -90.0F, 90.0F);
      mc.player.headYaw = nextYaw;
      mc.player.setYaw(nextYaw);
      mc.player.setPitch(nextPitch);
      idleTicks = 0;
   }

   /** Completes donor mode-1 RESET in the same age-10 global tick. */
   public static void finishDeltaModeOne() {
      if (frozenForForeground()) return;
      if (!deltaModeOneOwner || mc.player == null) return;
      Rotation target = new Rotation(FreeLookUtil.freeYaw, FreeLookUtil.freePitch);
      Rotation current = new Rotation(mc.player);
      float yawDelta = MathHelper.wrapDegrees(target.yaw - current.yaw);
      float pitchDelta = target.pitch - current.pitch;
      float totalDelta = Math.abs(yawDelta) + Math.abs(pitchDelta);
      float yawSpeed = totalDelta == 0.0F ? 0.0F : Math.abs(yawDelta / totalDelta) * 180.0F;
      float pitchSpeed = totalDelta == 0.0F ? 0.0F : Math.abs(pitchDelta / totalDelta) * 180.0F;
      float nextYaw = deltaSensitivityPatch(mc.player.getYaw(),
              mc.player.getYaw() + MathHelper.clamp(yawDelta, -yawSpeed, yawSpeed));
      float nextPitch = MathHelper.clamp(deltaSensitivityPatch(mc.player.getPitch(),
              mc.player.getPitch() + MathHelper.clamp(pitchDelta, -pitchSpeed, pitchSpeed)), -90.0F, 90.0F);
      mc.player.headYaw = nextYaw;
      mc.player.setYaw(nextYaw);
      mc.player.setPitch(nextPitch);
      currentTask = RotationTask.IDLE;
      currentPriority = 0;
      idleTicks = 0;
      deltaModeOneOwner = false;
      FreeLookUtil.active = false;
      // Donor Look.a(false) immediately reapplies the stored camera angle after
      // RotationProcessor's successful RESET turn.
      mc.player.setYaw(mc.player.getYaw()
              + MathHelper.wrapDegrees(FreeLookUtil.freeYaw - mc.player.getYaw()));
      mc.player.setPitch(FreeLookUtil.freePitch);
   }

   private static float deltaSensitivityPatch(float last, float current) {
      double sensitivity = mc.options.getMouseSensitivity().getValue() * 0.6000000498956214D
              + 0.19999998556632664D;
      double gcd = sensitivity * sensitivity * sensitivity * 8.0D;
      return (float) (last + Math.ceil(((current - last) / gcd) / 0.15000006556510925D)
              * gcd * 0.15000006556510925D);
   }

   public static void updateExact(Rotation target, int timeout, int priority) {
      updateExact(target, timeout, priority, 180.0F, 180.0F);
   }

   public static void updateExact(
           Rotation target,
           int timeout,
           int priority,
           float yawReturnSpeed,
           float pitchReturnSpeed) {
      if (frozenForForeground()) return;
      if (mc.player == null || currentPriority > priority) return;
      deltaModeOneOwner = false;
      if (currentTask.equals(RotationTask.IDLE)) {
         FreeLookUtil.freeYaw = mc.player.getYaw();
         FreeLookUtil.freePitch = mc.player.getPitch();
         FreeLookUtil.active = true;
      }
      currentYawSpeed = 180.0F;
      currentPitchSpeed = 180.0F;
      currentYawReturnSpeed = yawReturnSpeed;
      currentPitchReturnSpeed = pitchReturnSpeed;
      currentTimeout = timeout;
      currentPriority = priority;
      currentTask = RotationTask.AIM;
      targetRotation = target;
      mc.player.headYaw = target.yaw;
      mc.player.setYaw(target.yaw);
      mc.player.setPitch(MathHelper.clamp(target.pitch, -90.0F, 90.0F));
      idleTicks = 0;
   }

   public static void beginReset(float yawReturnSpeed, float pitchReturnSpeed) {
      if (mc.player == null || currentTask.equals(RotationTask.IDLE)) return;
      currentYawReturnSpeed = yawReturnSpeed;
      currentPitchReturnSpeed = pitchReturnSpeed;
      currentTask = RotationTask.RESET;
      idleTicks = 0;
   }

   static boolean updateRotation(Rotation targetRotation, float yawSpeed, float pitchSpeed) {
      if (frozenForForeground()) {
         return false;
      }
      if (mc.player == null) {
         return false;
      } else {
         Rotation currentRotation = new Rotation(mc.player);
         float yawDelta = MathHelper.wrapDegrees(targetRotation.yaw - currentRotation.yaw);
         float pitchDelta = targetRotation.pitch - currentRotation.pitch;
         float clampedYaw = Math.min(Math.abs(yawDelta), yawSpeed);
         float clampedPitch = Math.min(Math.abs(pitchDelta), pitchSpeed);
          float nextYaw = mc.player.getYaw()
                  + GCDUtil.getSensitivity(
                          MathHelper.clamp(
                                  yawDelta, -clampedYaw, clampedYaw));
          mc.player.headYaw = nextYaw;
          mc.player.setYaw(nextYaw);
         mc.player
                 .setPitch(
                         MathHelper.clamp(
                                 mc.player.getPitch()
                                         + GCDUtil.getSensitivity(MathHelper.clamp(pitchDelta, -clampedPitch, clampedPitch)),
                                 -90.0F, 90.0F));
         idleTicks = 0;
         return new Rotation(mc.player).getDelta(targetRotation) < 1.0F;
      }
   }

   public void stopRotation() {
      currentTask = RotationTask.IDLE;
      currentPriority = 0;
      deltaModeOneOwner = false;
      FreeLookUtil.active = false;
   }

   /** Snapshot of the whole rotation state (bot sessions swap it in/out per tick). */
   public record State(RotationTask task, float yawSpeed, float pitchSpeed, float yawReturnSpeed,
                       float pitchReturnSpeed, int priority, int timeout, int idleTicks,
                       Rotation target, boolean deltaOwner, float freeYaw, float freePitch, boolean freeActive) {
   }

   public static State captureState() {
      return new State(currentTask, currentYawSpeed, currentPitchSpeed, currentYawReturnSpeed,
              currentPitchReturnSpeed, currentPriority, currentTimeout, idleTicks,
              targetRotation, deltaModeOneOwner, FreeLookUtil.freeYaw, FreeLookUtil.freePitch, FreeLookUtil.active);
   }

   public static void restoreState(State state) {
      if (state == null) return;
      currentTask = state.task();
      currentYawSpeed = state.yawSpeed();
      currentPitchSpeed = state.pitchSpeed();
      currentYawReturnSpeed = state.yawReturnSpeed();
      currentPitchReturnSpeed = state.pitchReturnSpeed();
      currentPriority = state.priority();
      currentTimeout = state.timeout();
      idleTicks = state.idleTicks();
      targetRotation = state.target();
      deltaModeOneOwner = state.deltaOwner();
      FreeLookUtil.freeYaw = state.freeYaw();
      FreeLookUtil.freePitch = state.freePitch();
      FreeLookUtil.active = state.freeActive();
   }

   /** Hard reset for a session switch: keep this player's own yaw/pitch, drop any aim task. */
   public static void resetForSession() {
      currentTask = RotationTask.IDLE;
      currentPriority = 0;
      deltaModeOneOwner = false;
      targetRotation = null;
      idleTicks = 0;
      FreeLookUtil.active = false;
      if (mc.player != null) {
         FreeLookUtil.freeYaw = mc.player.getYaw();
         FreeLookUtil.freePitch = mc.player.getPitch();
      }
   }

   @Environment(EnvType.CLIENT)
   public static enum RotationTask {
      AIM,
      RESET,
      IDLE;
   }
}
