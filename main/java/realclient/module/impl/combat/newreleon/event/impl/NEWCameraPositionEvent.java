package realclient.module.impl.combat.newreleon.event.impl;

import net.minecraft.util.math.Vec3d;
import realclient.module.impl.combat.newreleon.event.NEWEvent;

public final class NEWCameraPositionEvent implements NEWEvent {
    private Vec3d pos;

    public NEWCameraPositionEvent(Vec3d pos) {
        this.pos = pos;
    }

    public Vec3d getPos() {
        return pos;
    }

    public void setPos(Vec3d pos) {
        this.pos = pos;
    }
}
