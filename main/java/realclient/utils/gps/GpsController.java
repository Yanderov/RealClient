package realclient.utils.gps;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.MathHelper;
import realclient.event.EventInit;
import realclient.event.impl.EventChangeWorld;
import realclient.event.render.EventScreenPre;
import realclient.renderengine.render.Renderer2D;
import realclient.utils.render.text.FontRegistry;

/** Compass waypoint used by {@code .gps}; it never starts Baritone or moves the player. */
@Environment(EnvType.CLIENT)
public final class GpsController {
   private static final net.minecraft.util.Identifier GPS_ARROW =
         net.minecraft.util.Identifier.of("realclient", "textures/hud/gps_arrow.png");
   public static final GpsController INSTANCE = new GpsController();
   private static volatile boolean active;
   private static volatile int targetX;
   private static volatile int targetZ;
   /** Dimension the target belongs to; a compass to another world is meaningless. */
   private static volatile String targetDimension;
   /** Event the compass points at, or null for plain coordinates. */
   private static volatile String targetEvent;

   private GpsController() {
   }

   public static void go(int x, int z) {
      go(x, z, null);
   }

   public static void go(int x, int z, String eventName) {
      MinecraftClient client = MinecraftClient.getInstance();
      targetDimension = client.world == null ? null : client.world.getRegistryKey().getValue().toString();
      targetX = x;
      targetZ = z;
      targetEvent = eventName;
      active = true;
   }

   public static void stop() {
      active = false;
      targetDimension = null;
      targetEvent = null;
   }

   /** A marker is stale once the player left its dimension. Transient null worlds
    *  during server transfers (e.g. /rtp across instances) must not kill it. */
   @EventInit
   public void onWorldChange(EventChangeWorld event) {
       MinecraftClient client = MinecraftClient.getInstance();
       String now = client.world == null ? null
             : client.world.getRegistryKey().getValue().toString();
       if (now == null || targetDimension == null || now.equals(targetDimension)) return;
      stop();
   }

   public static boolean isActive() {
      return active;
   }

   public static int targetX() {
      return targetX;
   }

   public static int targetZ() {
      return targetZ;
   }

   /** Minecraft yaw (0 = +Z/south, 90 = -X/west) that looks from the player toward the target offset. */
   public static float bearing(double dx, double dz) {
      return (float) Math.toDegrees(Math.atan2(-dx, dz));
   }

   /** Angle the arrow is turned by: 0 = straight ahead, positive = to the right (clockwise on screen). */
   public static float relative(double dx, double dz, float viewYaw) {
      return MathHelper.wrapDegrees(bearing(dx, dz) - viewYaw);
   }

   @EventInit
   public void renderCompass(EventScreenPre event) {
      if (!active) return;
      MinecraftClient client = event.client();
      if (client.player == null || client.world == null) return;
      String dimension = client.world.getRegistryKey().getValue().toString();
      if (targetDimension != null && !targetDimension.equals(dimension)) {
         stop();
         return;
      }
      // An event compass must not outlive the event it was made for.
      if (targetEvent != null && !realclient.utils.rwevent.EventTracker.contains(targetEvent, targetX, targetZ)) {
         stop();
         return;
      }

      double dx = targetX + 0.5 - client.player.getX();
      double dz = targetZ + 0.5 - client.player.getZ();
      double distance = Math.sqrt(dx * dx + dz * dz);
      float bearing = bearing(dx, dz);
      // relative to where the camera looks (interpolated every frame, also correct in F5 / FreeCam)
      float viewYaw = client.gameRenderer != null && client.gameRenderer.getCamera() != null
            ? client.gameRenderer.getCamera().getYaw() : client.player.getYaw();
      float relative = relative(dx, dz, viewYaw);

      // Silent GPS: only the arrow (its outlined chevron) and the distance in metres under it, no panel.
      Renderer2D renderer = event.renderer();
      float h = event.viewportHeight();
      float s = Math.max(0.6F, h / 1080.0F);
      float size = 84.0F * s * realclient.module.impl.visuals.GpsArrow.size();
      float cx = event.viewportWidth() * 0.5F;
      float cy = Math.max(size * 0.5F, h * 0.41F - Math.min(354.0F * s, h * 0.32F));
      int accent = realclient.module.impl.visuals.GpsArrow.color();
      // the texture points to the right, the compass angle is 0 = straight ahead (up on screen)
      renderer.pushRotationAround(relative - 90.0F, cx, cy);
      float glow = realclient.module.impl.visuals.GpsArrow.glowSize() * s;
      float strength = realclient.module.impl.visuals.GpsArrow.glowStrength();
      if (glow > 0.5F && strength > 0.01F) {
         int glowColor = ((int) (255.0F * strength) << 24) | (accent & 0xFFFFFF);
         renderer.drawImageBlurred(GPS_ARROW, cx - size * 0.5F, cy - size * 0.5F, size, size, glow, glowColor);
      }
      renderer.drawImage(GPS_ARROW, cx - size * 0.5F, cy - size * 0.5F, size, size, accent);
      renderer.popTransform();
      String label = Math.round(distance) + "m";
      renderer.textCenter(FontRegistry.SF_MEDIUM, cx, cy + size * 0.48F, 25.0F * s, label, 0xFFFFFFFF);
   }
}
