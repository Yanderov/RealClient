package realclient.utils.render.cape;

import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.network.ClientPlayerLikeState;
import net.minecraft.util.math.MathHelper;

public final class CapePhysics {
    public static final int PART_COUNT = 16;
    private static final int CONSTRAINT_ITERATIONS = 30;
    private static final float MAX_BEND = 20.0F;

    private final float[] x = new float[PART_COUNT];
    private final float[] y = new float[PART_COUNT];
    private final float[] z = new float[PART_COUNT];
    private final float[] previousX = new float[PART_COUNT];
    private final float[] previousY = new float[PART_COUNT];
    private final float[] previousZ = new float[PART_COUNT];

    private boolean initialized;
    private boolean sneaking;
    private int lastTick = Integer.MIN_VALUE;
    private float gravity = 25.0F;
    private float gravityX;
    private float gravityY = -1.0F;

    public void update(AbstractClientPlayerEntity player) {
        if (!initialized) {
            initialize();
            applyMovement(1.0F, 1.0F, 0.0F);
            for (int i = 0; i < 5; i++) {
                applyPlayerMovement(player);
                simulate();
            }
            lastTick = player.age;
            return;
        }
        if (lastTick == player.age) return;
        lastTick = player.age;
        applyPlayerMovement(player);
        simulate();
    }

    private void initialize() {
        for (int i = 0; i < PART_COUNT; i++) {
            x[i] = previousX[i] = -i;
            y[i] = previousY[i] = -i;
            z[i] = previousZ[i] = 0.0F;
        }
        initialized = true;
    }

    private void applyPlayerMovement(AbstractClientPlayerEntity player) {
        ClientPlayerLikeState chase = player.getState();
        double followX = chase.lerpX(1.0F) - player.getX();
        double followZ = chase.lerpZ(1.0F) - player.getZ();
        float yawRadians = player.getBodyYaw() * MathHelper.RADIANS_PER_DEGREE;
        float sin = MathHelper.sin(yawRadians);
        float back = -MathHelper.cos(yawRadians);
        boolean swimming = player.isInSwimmingPose();
        float heightMultiplier = swimming ? 10.0F : 5.0F;
        float fallAssist = MathHelper.clamp((float) ((player.lastY - player.getY()) * 10.0), 0.0F, 1.0F);

        gravity = swimming ? 2.5F : 25.0F;
        gravityX = 0.0F;
        gravityY = -1.0F;

        float moveX = (float) (player.getX() - player.lastX);
        float moveZ = (float) (player.getZ() - player.lastZ);
        float cosYaw = MathHelper.cos(-yawRadians);
        float sinYaw = MathHelper.sin(-yawRadians);
        float localStrafe = cosYaw * moveX - sinYaw * moveZ;

        boolean crouching = player.isInSneakingPose();
        float changeX = (float) (followX * sin + followZ * back) + fallAssist
                + (crouching && !sneaking ? 3.0F : 0.0F);
        float changeY = (float) ((player.getY() - player.lastY) * heightMultiplier)
                + (crouching && !sneaking ? 1.0F : 0.0F);
        float changeZ = -localStrafe * 3.0F;
        sneaking = crouching;

        if (swimming) {
            float angle = (player.getPitch() + 90.0F) * MathHelper.RADIANS_PER_DEGREE;
            float cos = MathHelper.cos(angle);
            float rotationSin = MathHelper.sin(angle);
            float oldGravityX = gravityX;
            gravityX = cos * oldGravityX - rotationSin * gravityY;
            gravityY = rotationSin * oldGravityX + cos * gravityY;
            float oldChangeX = changeX;
            changeX = cos * oldChangeX - rotationSin * changeY;
            changeY = rotationSin * oldChangeX + cos * changeY;
        }
        applyMovement(changeX, changeY, changeZ);
    }

    private void simulate() {
        applyGravity();
        preventClipping();
        preventSelfClipping();
        applyConstraints();
        preventSelfClipping();
        preventHardBends();
        limitLength();
    }

    private void applyGravity() {
        float downX = gravityX * gravity * 0.05F;
        float downY = gravityY * gravity * 0.05F;
        for (int i = 1; i < PART_COUNT; i++) {
            previousX[i] = x[i];
            previousY[i] = y[i];
            previousZ[i] = z[i];
            x[i] += downX;
            y[i] += downY;
        }
    }

    private void applyConstraints() {
        for (int iteration = 0; iteration < CONSTRAINT_ITERATIONS; iteration++) {
            for (int b = PART_COUNT - 1; b > 0; b--) {
                int a = b - 1;
                float dx = x[a] - x[b], dy = y[a] - y[b], dz = z[a] - z[b];
                float length = MathHelper.sqrt(dx * dx + dy * dy + dz * dz);
                if (length < 1.0E-4F) continue;
                float inv = 1.0F / length;
                float centerX = (x[a] + x[b]) * 0.5F;
                float centerY = (y[a] + y[b]) * 0.5F;
                float centerZ = (z[a] + z[b]) * 0.5F;
                if (a != 0) {
                    x[a] = centerX + dx * inv * 0.5F;
                    y[a] = centerY + dy * inv * 0.5F;
                    z[a] = centerZ + dz * inv * 0.5F;
                }
                x[b] = centerX - dx * inv * 0.5F;
                y[b] = centerY - dy * inv * 0.5F;
                z[b] = centerZ - dz * inv * 0.5F;
            }
        }
    }

    private void limitLength() {
        for (int b = 1; b < PART_COUNT; b++) {
            int a = b - 1;
            float dx = x[a] - x[b], dy = y[a] - y[b], dz = z[a] - z[b];
            float length = MathHelper.sqrt(dx * dx + dy * dy + dz * dz);
            if (length < 1.0E-4F) continue;
            float inv = 1.0F / length;
            x[b] = x[a] - dx * inv;
            y[b] = y[a] - dy * inv;
            z[b] = z[a] - dz * inv;
        }
    }

    private void preventSelfClipping() {
        boolean clipped;
        int runs = 0;
        do {
            clipped = false;
            for (int a = 0; a < PART_COUNT; a++) {
                for (int b = a + 1; b < PART_COUNT; b++) {
                    float dx = x[a] - x[b], dy = y[a] - y[b], dz = z[a] - z[b];
                    float lengthSquared = dx * dx + dy * dy + dz * dz;
                    if (lengthSquared >= 0.99F) continue;
                    clipped = true;
                    runs++;
                    float length = MathHelper.sqrt(lengthSquared);
                    if (length < 1.0E-4F) continue;
                    float scale = 0.5F / length;
                    float centerX = (x[a] + x[b]) * 0.5F;
                    float centerY = (y[a] + y[b]) * 0.5F;
                    float centerZ = (z[a] + z[b]) * 0.5F;
                    if (a != 0) {
                        x[a] = centerX + dx * scale;
                        y[a] = centerY + dy * scale;
                        z[a] = centerZ + dz * scale;
                    }
                    x[b] = centerX - dx * scale;
                    y[b] = centerY - dy * scale;
                    z[b] = centerZ - dz * scale;
                }
            }
        } while (clipped && runs < 32);
    }

    private void preventHardBends() {
        for (int i = 1; i < PART_COUNT - 2; i++) {
            float abx = x[i - 1] - x[i];
            float aby = y[i - 1] - y[i];
            float cbx = x[i - 1] - x[i + 1];
            float cby = y[i - 1] - y[i + 1];
            float angle = (float) Math.toDegrees(Math.atan2(abx * cby - aby * cbx, abx * cbx + aby * cby));
            if (angle < -MAX_BEND) replaceNext(i, -MAX_BEND * 2.0F);
            else if (angle > MAX_BEND) replaceNext(i, MAX_BEND * 2.0F);
        }
    }

    private void replaceNext(int middle, float degrees) {
        float dx = x[middle] - x[middle - 1];
        float dy = y[middle] - y[middle - 1];
        float radians = degrees * MathHelper.RADIANS_PER_DEGREE;
        float cos = MathHelper.cos(radians), sin = MathHelper.sin(radians);
        x[middle + 1] = cos * dx - sin * dy + x[middle];
        y[middle + 1] = sin * dx + cos * dy + y[middle];
        z[middle + 1] = z[middle];
    }

    private void preventClipping() {
        for (int i = 1; i < PART_COUNT; i++) {
            if (x[i] > x[0]) x[i] = x[0];
            float progress = i / (float) PART_COUNT;
            float maxZ = progress * progress * 5.0F;
            float difference = z[0] - z[i];
            if (difference > maxZ) z[i] = z[0] - maxZ;
            else if (difference < -maxZ) z[i] = z[0] + maxZ;
        }
    }

    private void applyMovement(float moveX, float moveY, float moveZ) {
        previousX[0] = x[0];
        previousY[0] = y[0];
        previousZ[0] = z[0];
        x[0] += moveX;
        y[0] += moveY;
        z[0] += moveZ;
    }

    public float lerpX(int part, float delta) {
        return MathHelper.lerp(delta, previousX[part], x[part]);
    }

    public float lerpY(int part, float delta) {
        return MathHelper.lerp(delta, previousY[part], y[part]);
    }

    public float lerpZ(int part, float delta) {
        return MathHelper.lerp(delta, previousZ[part], z[part]);
    }

    public float rotation(int part, float delta) {
        int current = part == PART_COUNT - 1 ? part - 1 : part;
        int next = current + 1;
        float dx = lerpX(next, delta) - lerpX(current, delta);
        float dy = lerpY(next, delta) - lerpY(current, delta);
        return (float) Math.toDegrees(Math.atan2(dx, dy)) + 180.0F;
    }
}
