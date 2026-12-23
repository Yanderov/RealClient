package realclient.module.impl.movement;

import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;

/**
 * Remembers what position / rotation the server has last been told about, per connection
 * (a port of zenith's MovePacketTracker). Fed with every move packet that was really sent.
 */
public final class MoveTracker {
   private static final Object LOCK = new Object();
   private static final Map<ClientConnection, MoveState> STATES = new WeakHashMap<>();

   private static boolean tracking;

   private MoveTracker() {
   }

   /** Starts listening to every sent packet (once); modules call this from their constructor. */
   public static synchronized void ensureTracking() {
      if (tracking) return;
      tracking = true;
      realclient.event.EventManager.register(new Listener());
   }

   public static final class Listener {
      @realclient.event.EventInit(0)
      public void onPacketSent(realclient.event.impl.EventPacketPostSend event) {
         net.minecraft.client.network.ClientPlayNetworkHandler handler = net.minecraft.client.MinecraftClient.getInstance().getNetworkHandler();
         if (handler != null) MoveTracker.onPacketSent(handler.getConnection(), event.getPacket());
      }
   }

   public static ConnectionState snapshot(ClientConnection connection, double x, double y, double z, float yaw, float pitch,
                                          boolean onGround, boolean horizontalCollision) {
      if (connection == null) {
         return new ConnectionState(null, 0L, 0L, 0L, x, y, z, isFinite(x, y, z), yaw, pitch, isFinite(yaw, pitch), true,
               onGround, horizontalCollision);
      }
      synchronized (LOCK) {
         MoveState s = STATES.computeIfAbsent(connection, c -> new MoveState());
         if (!s.positionInitialized && isFinite(x, y, z)) {
            s.positionInitialized = true;
            s.positionKnown = true;
            s.x = x;
            s.y = y;
            s.z = z;
         }
         if (!s.rotationInitialized && isFinite(yaw, pitch)) {
            s.rotationInitialized = true;
            s.rotationKnown = true;
            s.yaw = yaw;
            s.pitch = pitch;
         }
         if (!s.groundInitialized) {
            s.groundInitialized = true;
            s.onGround = onGround;
            s.horizontalCollision = horizontalCollision;
         }
         return new ConnectionState(connection, s.movementRevision, s.positionRevision, s.lookRevision, s.x, s.y, s.z,
               s.positionKnown, s.yaw, s.pitch, s.rotationKnown, s.groundInitialized, s.onGround, s.horizontalCollision);
      }
   }

   /** Records a packet that has just been sent on the connection. */
   public static void onPacketSent(ClientConnection connection, Packet<?> packet) {
      if (connection == null || !(packet instanceof PlayerMoveC2SPacket move)) return;
      synchronized (LOCK) {
         MoveState s = STATES.computeIfAbsent(connection, c -> new MoveState());
         s.movementRevision++;
         s.groundInitialized = true;
         s.onGround = move.isOnGround();
         s.horizontalCollision = move.horizontalCollision();
         if (move.changesPosition()) {
            double x = move.getX(s.positionKnown ? s.x : 0.0);
            double y = move.getY(s.positionKnown ? s.y : 0.0);
            double z = move.getZ(s.positionKnown ? s.z : 0.0);
            s.positionInitialized = true;
            s.positionRevision++;
            s.x = x;
            s.y = y;
            s.z = z;
            s.positionKnown = isFinite(x, y, z);
         }
         if (move.changesLook()) {
            float yaw = move.getYaw(s.rotationKnown ? s.yaw : 0.0F);
            float pitch = move.getPitch(s.rotationKnown ? s.pitch : 0.0F);
            s.rotationInitialized = true;
            s.lookRevision++;
            s.yaw = yaw;
            s.pitch = pitch;
            s.rotationKnown = isFinite(yaw, pitch);
         }
      }
   }

   /** What changed on the connection since {@code since} was taken. */
   public static Observation observe(ConnectionState since) {
      if (since == null) {
         return new Observation(0, 0, 0, false, 0, 0, false, false, false, false, false, false, false, false);
      }
      ClientConnection connection = since.connection();
      if (connection == null) {
         return new Observation(since.x(), since.y(), since.z(), since.positionKnown(), since.yaw(), since.pitch(),
               since.rotationKnown(), since.groundKnown(), since.onGround(), since.horizontalCollision(),
               false, false, false, false);
      }
      synchronized (LOCK) {
         MoveState s = STATES.get(connection);
         if (s == null) {
            return new Observation(since.x(), since.y(), since.z(), since.positionKnown(), since.yaw(), since.pitch(),
                  since.rotationKnown(), since.groundKnown(), since.onGround(), since.horizontalCollision(),
                  false, false, false, connection.isOpen());
         }
         return new Observation(s.x, s.y, s.z, s.positionKnown, s.yaw, s.pitch, s.rotationKnown, s.groundInitialized,
               s.onGround, s.horizontalCollision, s.movementRevision != since.movementRevision(),
               s.positionRevision != since.positionRevision(), s.lookRevision != since.lookRevision(), connection.isOpen());
      }
   }

   private static boolean isFinite(double x, double y, double z) {
      return Double.isFinite(x) && Double.isFinite(y) && Double.isFinite(z);
   }

   private static boolean isFinite(float yaw, float pitch) {
      return Float.isFinite(yaw) && Float.isFinite(pitch);
   }

   public record Observation(double x, double y, double z, boolean positionKnown, float yaw, float pitch,
                             boolean rotationKnown, boolean groundKnown, boolean onGround, boolean horizontalCollision,
                             boolean movementObserved, boolean positionObserved, boolean lookObserved,
                             boolean connectionOpen) {
      public boolean hasRotation() {
         return rotationKnown && connectionOpen;
      }
   }

   public record ConnectionState(ClientConnection connection, long movementRevision, long positionRevision,
                                 long lookRevision, double x, double y, double z, boolean positionKnown, float yaw,
                                 float pitch, boolean rotationKnown, boolean groundKnown, boolean onGround,
                                 boolean horizontalCollision) {
   }

   private static final class MoveState {
      boolean positionInitialized;
      boolean positionKnown;
      double x;
      double y;
      double z;
      boolean rotationInitialized;
      boolean rotationKnown;
      float yaw;
      float pitch;
      boolean groundInitialized;
      boolean onGround;
      boolean horizontalCollision;
      long movementRevision;
      long positionRevision;
      long lookRevision;
   }
}
