package realclient.module.impl.combat.aura.event.impl;

import net.minecraft.util.math.Vec3d;
import realclient.module.impl.combat.aura.event.AuraEvent;

public final class CameraPositionEvent implements AuraEvent {
    private Vec3d pos;

    public CameraPositionEvent(Vec3d pos) {
        this.pos = pos;
    }

    public Vec3d getPos() {
        return pos;
    }

    public void setPos(Vec3d pos) {
        this.pos = pos;
    }
}
