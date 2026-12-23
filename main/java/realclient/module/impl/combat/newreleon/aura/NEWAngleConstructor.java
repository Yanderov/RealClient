package realclient.module.impl.combat.newreleon.aura;

import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.Vec2f;
import net.minecraft.util.math.Vec3d;
import realclient.module.impl.combat.newreleon.aura.impl.NEWRotateConstructor;

public class NEWAngleConstructor {
    private final NEWAngle angle;
    private final Vec3d vec3d;
    private final Entity entity;
    private final NEWRotateConstructor angleSmooth;
    private final int ticksUntilReset;
    private final float resetThreshold;
    private final boolean moveCorrection;
    private final boolean freeCorrection;
    private boolean changeLook;

    public NEWAngleConstructor(NEWAngle angle, Vec3d vec3d, Entity entity, NEWRotateConstructor angleSmooth, int ticksUntilReset, float resetThreshold, boolean moveCorrection, boolean freeCorrection) {
        this.angle = angle;
        this.vec3d = vec3d;
        this.entity = entity;
        this.angleSmooth = angleSmooth;
        this.ticksUntilReset = ticksUntilReset;
        this.resetThreshold = resetThreshold;
        this.moveCorrection = moveCorrection;
        this.freeCorrection = freeCorrection;
    }

    public NEWAngle nextRotation(NEWAngle fromAngle, boolean isResetting) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (isResetting && client != null && client.player != null) {
            Vec2f rotationVector = client.player.getRotationClient();
            return angleSmooth.limitAngleChange(fromAngle, NEWMathAngle.fromVec2f(rotationVector));
        }
        return angleSmooth.limitAngleChange(fromAngle, angle, vec3d, entity);
    }

    public NEWAngle getAngle() {
        return angle;
    }

    public Vec3d getVec3d() {
        return vec3d;
    }

    public Entity getEntity() {
        return entity;
    }

    public int getTicksUntilReset() {
        return ticksUntilReset;
    }

    public float getResetThreshold() {
        return resetThreshold;
    }

    public boolean isMoveCorrection() {
        return moveCorrection;
    }

    public boolean isFreeCorrection() {
        return freeCorrection;
    }

    public boolean isChangeLook() {
        return changeLook;
    }

    public void setChangeLook(boolean changeLook) {
        this.changeLook = changeLook;
    }
}
