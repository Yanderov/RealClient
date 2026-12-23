package realclient.utils.rotation;

import net.minecraft.util.math.Vec2f;

public class Vec2 {
    private final float x;
    private final float y;

    public Vec2(float wrapDelta, float value) {
        this.x = wrapDelta;
        this.y = value;
    }

    public float length() {
        return (float)Math.sqrt(this.x * this.x + this.y * this.y);
    }

    public float getX() {
        return this.x;
    }

    public float getY() {
        return this.y;
    }

    public Vec2f toVec2f() {
        return new Vec2f(this.x, this.y);
    }

    public boolean isWithin(float value) {
        return this.isWithin(value, value);
    }

    public boolean isWithin(float value, float value2) {
        return Math.abs(this.x) <= value && Math.abs(this.y) <= value2;
    }
}
