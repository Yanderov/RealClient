package vesence.utils.party;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

@Environment(EnvType.CLIENT)
public final class PartyMember {

   public final String name;
   public volatile String uuid;
   public volatile boolean leader;

   public volatile double x;
   public volatile double y;
   public volatile double z;
   public volatile String dimension = "";
   public volatile float yaw;
   public volatile float health = -1f;

   public volatile long lastUpdateMs = 0L;
   public volatile boolean hasPosition = false;

   public PartyMember(String name, String uuid) {
      this.name = name;
      this.uuid = uuid;
   }

   public void updatePosition(double x, double y, double z, String dimension, float yaw, float health) {
      this.x = x;
      this.y = y;
      this.z = z;
      this.dimension = dimension == null ? "" : dimension;
      this.yaw = yaw;
      this.health = health;
      this.lastUpdateMs = System.currentTimeMillis();
      this.hasPosition = true;
   }

   public boolean isPositionFresh(long maxAgeMs) {
      return hasPosition && (System.currentTimeMillis() - lastUpdateMs) <= maxAgeMs;
   }
}
