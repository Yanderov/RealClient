package realclient.zenith.event;

import net.minecraft.util.math.Vec3d;
import realclient.event.Event;

/** An explosion packet was applied: centre and radius. */
public class ZExplosionEvent extends Event {
    private final Vec3d vec;
    private final float value;

    public ZExplosionEvent(Vec3d vec, float value) {
        this.vec = vec;
        this.value = value;
    }

    public Vec3d getVec() {
        return vec;
    }

    public float getValue() {
        return value;
    }
}
