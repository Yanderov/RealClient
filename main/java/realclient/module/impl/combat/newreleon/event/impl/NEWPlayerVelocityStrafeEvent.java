package realclient.module.impl.combat.newreleon.event.impl;

import net.minecraft.util.math.Vec3d;
import realclient.module.impl.combat.newreleon.event.NEWEvent;

public final class NEWPlayerVelocityStrafeEvent implements NEWEvent {
    private final Vec3d movementInput;
    private final float speed;
    private final float yaw;
    private Vec3d velocity;

    public NEWPlayerVelocityStrafeEvent(Vec3d movementInput, float speed, float yaw, Vec3d velocity) {
        this.movementInput = movementInput;
        this.speed = speed;
        this.yaw = yaw;
        this.velocity = velocity;
    }

    public Vec3d getMovementInput() {
        return movementInput;
    }

    public float getSpeed() {
        return speed;
    }

    public float getYaw() {
        return yaw;
    }

    public Vec3d getVelocity() {
        return velocity;
    }

    public void setVelocity(Vec3d velocity) {
        this.velocity = velocity;
    }
}
