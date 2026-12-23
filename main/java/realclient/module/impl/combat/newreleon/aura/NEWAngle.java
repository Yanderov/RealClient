package realclient.module.impl.combat.newreleon.aura;

import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import realclient.module.impl.combat.newreleon.aura.util.NEWMathUtils;

public class NEWAngle {
    public static final NEWAngle DEFAULT = new NEWAngle(0.0f, 0.0f);

    private float yaw;
    private float pitch;

    public NEWAngle(float yaw, float pitch) {
        this.yaw = yaw;
        this.pitch = MathHelper.clamp(pitch, -90.0f, 90.0f);
    }

    public float getYaw() {
        return yaw;
    }

    public float getPitch() {
        return pitch;
    }

    public void setYaw(float yaw) {
        this.yaw = yaw;
    }

    public void setPitch(float pitch) {
        this.pitch = MathHelper.clamp(pitch, -90.0f, 90.0f);
    }

    public NEWAngle adjustSensitivity() {
        double gcd = NEWMathUtils.computeGcd();
        NEWAngle previous = NEWAngleConnection.INSTANCE.getServerAngle();
        return new NEWAngle(
                adjustAxis(yaw, previous.getYaw(), gcd, true),
                MathHelper.clamp(adjustAxis(pitch, previous.getPitch(), gcd, false), -90.0f, 90.0f)
        );
    }

    public NEWAngle random(float radius) {
        return new NEWAngle(yaw + NEWMathUtils.getRandom(-radius, radius), pitch + NEWMathUtils.getRandom(-radius, radius));
    }

    public NEWAngle addYaw(float yaw) {
        return new NEWAngle(this.yaw + yaw, pitch);
    }

    public NEWAngle addPitch(float pitch) {
        this.pitch = MathHelper.clamp(this.pitch + pitch, -90.0f, 90.0f);
        return this;
    }

    public NEWAngle of(NEWAngle angle) {
        return new NEWAngle(angle.getYaw(), angle.getPitch());
    }

    public Vec3d toVector() {
        float pitchRadians = pitch * ((float) Math.PI / 180.0f);
        float yawRadians = -yaw * ((float) Math.PI / 180.0f);
        float yawCos = MathHelper.cos(yawRadians);
        float yawSin = MathHelper.sin(yawRadians);
        float pitchCos = MathHelper.cos(pitchRadians);
        float pitchSin = MathHelper.sin(pitchRadians);
        return new Vec3d(yawSin * pitchCos, -pitchSin, yawCos * pitchCos);
    }

    private float adjustAxis(float axisValue, float previousValue, double gcd, boolean wrap) {
        if (gcd <= 0.0D) {
            return wrap ? MathHelper.wrapDegrees(axisValue) : axisValue;
        }
        float delta = wrap ? MathHelper.wrapDegrees(axisValue - previousValue) : axisValue - previousValue;
        return previousValue + Math.round(delta / gcd) * (float) gcd;
    }

    @Override
    public String toString() {
        return "NEWAngle{yaw=" + yaw + ", pitch=" + pitch + '}';
    }

    public static final class NEWVecRotation {
        private final NEWAngle angle;
        private final Vec3d vec;

        public NEWVecRotation(NEWAngle angle, Vec3d vec) {
            this.angle = angle;
            this.vec = vec;
        }

        public NEWAngle getAngle() {
            return angle;
        }

        public Vec3d getVec() {
            return vec;
        }
    }
}
