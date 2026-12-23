package realclient.zenith;

import lombok.Generated;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

public class RotationAngle {
    private final float yaw;
    private final float pitch;
    private boolean fromPlayer;
    public static final RotationAngle ZERO = new RotationAngle(0.0F, 0.0F);

    public RotationAngle(float value, float pitch2) {
        this(value, pitch2, false);
    }

    public RotationAngle(float value, float value2, boolean flag) {
        this.yaw = value;
        this.pitch = MathHelper.clamp(value2, -90.0F, 90.0F);
        this.fromPlayer = flag;
    }

    public static RotationAngle lookAt(Vec3d center, Vec3d vec) {
        return fromDirection(center.subtract(vec));
    }

    public static RotationAngle fromDirection(Vec3d vec) {
        double x = vec.x;
        double y = vec.y;
        double z = vec.z;
        return new RotationAngle(
            (float)MathHelper.wrapDegrees(Math.toDegrees(Math.atan2(z, x)) - 90.0),
            (float)MathHelper.wrapDegrees(-Math.toDegrees(Math.atan2(y, Math.sqrt(x * x + z * z))))
        );
    }

    public float angleTo(RotationAngle lookAt) {
        return Math.min(this.deltaTo(lookAt).length(), 180.0F);
    }

    public Vec2 deltaTo(RotationAngle hypot) {
        return new Vec2(this.wrapDelta(hypot.yaw, this.yaw), this.wrapDelta(hypot.pitch, this.pitch));
    }

    public Vec2 rawDeltaTo(RotationAngle rotationAngle) {
        return new Vec2(rotationAngle.yaw - this.yaw, rotationAngle.pitch - this.pitch);
    }

    private float wrapDelta(float value, float yaw2) {
        return MathHelper.wrapDegrees(value - yaw2);
    }

    public boolean isWithin(RotationAngle rotationAngle, float value) {
        return this.angleTo(rotationAngle) <= value;
    }

    public boolean isFromPlayer() {
        return this.fromPlayer;
    }

    public Vec3d toVector() {
        return Vec3d.fromPolar(this.pitch, this.yaw);
    }

    public RotationAngle stepTowards(RotationAngle rotationAngle, float max, float value) {
        Vec2 deltaTo = this.deltaTo(rotationAngle);
        float length = deltaTo.length();
        if (!(length <= 0.0F) && !Float.isNaN(length)) {
            float max2 = Math.abs(deltaTo.getX() / length) * max;
            float max3 = Math.abs(deltaTo.getY() / length) * value;
            float value2 = MathHelper.clamp(deltaTo.getX(), -max2, max2);
            float value3 = MathHelper.clamp(deltaTo.getY(), -max3, max3);
            return new RotationAngle(this.yaw + value2, this.pitch + value3);
        } else {
            return this;
        }
    }

    public boolean isInvalid() {
        return Float.isInfinite(this.yaw) || Float.isNaN(this.yaw) || Float.isInfinite(this.pitch) || Float.isNaN(this.pitch);
    }

    public static float getSensitivityGcd() {
        double value = MinecraftClient.getInstance().options.getMouseSensitivity().getValue() * 0.6F + 0.2F;
        return (float)(value * value * value * 8.0 * 0.15F);
    }

    public RotationAngle applySensitivity(RotationAngle obj) {
        if (!this.fromPlayer && !this.equals(obj)) {
            Vec2 deltaTo = obj.deltaTo(this);
            float sensitivityGcd = getSensitivityGcd();
            if (!Float.isNaN(sensitivityGcd) && !Float.isInfinite(sensitivityGcd) && !(sensitivityGcd <= 0.0F)) {
                float value = Math.round(deltaTo.getX() / sensitivityGcd) * sensitivityGcd;
                float value2 = Math.round(deltaTo.getY() / sensitivityGcd) * sensitivityGcd;
                return new RotationAngle(obj.getYaw() + value, obj.getPitch() + value2, true);
            } else {
                return this;
            }
        } else {
            return this;
        }
    }

    public RotationAngle add(float current, float value) {
        return new RotationAngle(this.yaw + current, MathHelper.clamp(this.pitch + value, -90.0F, 90.0F));
    }

    public RotationAngle addDelta(Vec2 deltaTo) {
        return new RotationAngle(this.yaw + deltaTo.getX(), MathHelper.clamp(this.pitch + deltaTo.getY(), -90.0F, 90.0F));
    }

    @Override
    public boolean equals(Object obj) {
        return !(obj instanceof RotationAngle var2) ? false : var2.yaw == this.yaw && var2.pitch == this.pitch;
    }

    @Generated
    public float getYaw() {
        return this.yaw;
    }

    @Generated
    public float getPitch() {
        return this.pitch;
    }
}
