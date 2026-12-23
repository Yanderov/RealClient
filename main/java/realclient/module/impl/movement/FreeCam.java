package realclient.module.impl.movement;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.option.Perspective;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import realclient.event.EventInit;
import realclient.event.impl.EventUpdate;
import realclient.event.player.EventInput;
import realclient.event.player.EventLook;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.Setting;
import realclient.module.api.setting.impl.SliderSetting;

/**
 * Free camera, ported 1:1 from the dimasik FreeCam: the camera flies on its own yaw/pitch, the player keeps its
 * rotation and stands still, the perspective is forced to first person and the camera glides back on disable.
 */
@IModule(name = "FreeCam", description = "Свободная камера", category = Category.MISC, bind = -1)
@Environment(EnvType.CLIENT)
public class FreeCam extends Module {
   private final SliderSetting speedXZ = new SliderSetting("Скорость XZ", 0.5, 0.1, 1.5, 0.05, false);
   private final SliderSetting speedY = new SliderSetting("Скорость Y", 0.5, 0.1, 1.5, 0.05, false);

   private Vec3d cameraPos;
   private Vec3d prevCameraPos;
   private float playerYaw;
   private float playerPitch;
   private boolean hasPlayerRotation;
   private Perspective savedPerspective;
   private static float cameraYaw;
   private static float cameraPitch;

   public FreeCam() {
      addSettings(new Setting[]{speedXZ, speedY});
   }

   public static FreeCam getInstance() {
      return (FreeCam) realclient.RealClient.get.manager.getModule(FreeCam.class);
   }

   public static float getCameraYaw() {
      return cameraYaw;
   }

   public static float getCameraPitch() {
      return cameraPitch;
   }

   @Override
   public void onEnable() {
      FreecamState.exiting = false;
      savedPerspective = mc.options.getPerspective();
      // like spectator noclip: without this the cave/occlusion culling hides everything once the camera is inside blocks
      mc.chunkCullingEnabled = false;
      if (mc.player != null && mc.gameRenderer != null && mc.gameRenderer.getCamera() != null) {
         playerYaw = mc.player.getYaw();
         playerPitch = mc.player.getPitch();
         hasPlayerRotation = true;
         cameraYaw = mc.gameRenderer.getCamera().getYaw();
         cameraPitch = mc.gameRenderer.getCamera().getPitch();
         cameraPos = prevCameraPos = mc.gameRenderer.getCamera().getCameraPos();
         publish();
      }
      super.onEnable();
   }

   @Override
   public void onDisable() {
      if (hasPlayerRotation && mc.player != null) {
         mc.player.setYaw(playerYaw);
         mc.player.setPitch(playerPitch);
      }
      if (cameraPos != null && mc.player != null && mc.world != null) {
         FreecamState.exiting = true;
         FreecamState.exitStartPos = cameraPos;
         FreecamState.exitStartYaw = cameraYaw;
         FreecamState.exitStartPitch = cameraPitch;
         FreecamState.exitStartNanos = System.nanoTime();
      } else {
         restorePerspective();
      }
      FreecamState.pos = null;
      FreecamState.prevPos = null;
      cameraPos = null;
      prevCameraPos = null;
      hasPlayerRotation = false;
      mc.chunkCullingEnabled = true;
      super.onDisable();
   }

   /** Called by the camera mixin when the exit glide is over. */
   public static void finishExit() {
      FreecamState.exiting = false;
      FreecamState.exitStartPos = null;
      FreeCam module = getInstance();
      if (module != null) module.restorePerspective();
   }

   private void restorePerspective() {
      if (savedPerspective != null && mc.options != null) {
         mc.options.setPerspective(savedPerspective);
      }
      savedPerspective = null;
   }

   private void publish() {
      FreecamState.prevPos = prevCameraPos;
      FreecamState.pos = cameraPos;
      FreecamState.prevYaw = FreecamState.yaw = cameraYaw;
      FreecamState.prevPitch = FreecamState.pitch = cameraPitch;
   }

   /** Clears this instance's camera fields on a bot session switch (fields are shared across sessions). */
   public void resetForSessionSwitch() {
      cameraPos = null;
      prevCameraPos = null;
      hasPlayerRotation = false;
   }

   @EventInit
   public void onUpdate(EventUpdate event) {
      if (realclient.bots.BotContext.background()) return;
      if (mc.player == null || mc.world == null) return;
      if (cameraPos == null) {
         Vec3d start = mc.gameRenderer.getCamera().getCameraPos();
         cameraPos = prevCameraPos = start;
      }
      mc.chunkCullingEnabled = false;
      if (mc.options.getPerspective() != Perspective.FIRST_PERSON) {
         mc.options.setPerspective(Perspective.FIRST_PERSON);
      }

      // the player keeps its own rotation and does not move
      if (hasPlayerRotation) {
         mc.player.setYaw(playerYaw);
         mc.player.setPitch(playerPitch);
      }
      mc.player.setVelocity(Vec3d.ZERO);

      prevCameraPos = cameraPos;
      float xz = speedXZ.get().floatValue();
      float y = speedY.get().floatValue();
      float yaw = cameraYaw;
      double forward = 0.0;
      double strafe = 0.0;
      if (mc.options.forwardKey.isPressed()) forward++;
      if (mc.options.backKey.isPressed()) forward--;
      if (mc.options.leftKey.isPressed()) strafe++;
      if (mc.options.rightKey.isPressed()) strafe--;

      double dx = 0.0;
      double dz = 0.0;
      if (forward != 0.0 || strafe != 0.0) {
         if (forward != 0.0) {
            if (strafe > 0.0) {
               yaw += forward > 0.0 ? -45.0F : 45.0F;
            } else if (strafe < 0.0) {
               yaw += forward > 0.0 ? 45.0F : -45.0F;
            }
            strafe = 0.0;
            forward = forward > 0.0 ? 1.0 : -1.0;
         }
         dx = forward * xz * MathHelper.cos((float) Math.toRadians(yaw + 90.0F))
               + strafe * xz * MathHelper.sin(Math.toRadians(yaw + 90.0F));
         dz = forward * xz * MathHelper.sin((float) Math.toRadians(yaw + 90.0F))
               - strafe * xz * MathHelper.cos(Math.toRadians(yaw + 90.0F));
      }
      cameraPos = cameraPos.add(dx, 0.0, dz);
      if (mc.options.jumpKey.isPressed()) cameraPos = cameraPos.add(0.0, y, 0.0);
      if (mc.options.sneakKey.isPressed()) cameraPos = cameraPos.add(0.0, -y, 0.0);
      publish();
   }

   /** The player must not walk around while the camera flies. */
   @EventInit
   public void onInput(EventInput event) {
      if (realclient.bots.BotContext.background()) return;
      event.setForward(0.0F);
      event.setStrafe(0.0F);
      event.setJump(false);
      event.setSneak(false);
      event.setSprint(false);
   }

   /** Mouse look turns the camera only; the player look is cancelled. */
   @EventInit
   public void onLook(EventLook event) {
      if (realclient.bots.BotContext.background()) return;
      cameraYaw += (float) event.getYaw() * 0.15F;
      cameraPitch = Math.clamp(cameraPitch + (float) event.getPitch() * 0.15F, -90.0F, 90.0F);
      FreecamState.yaw = cameraYaw;
      FreecamState.pitch = cameraPitch;
      event.cancel();
   }
}
