package realclient.module.impl.combat.newreleon.aura.rotations;

import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import realclient.module.impl.combat.newreleon.aura.NEWAngle;
import realclient.module.impl.combat.newreleon.aura.impl.NEWRotateConstructor;

/** ReallyWorld multipoint, acceleration-limited rotation ported from Silent's rotation handler. */
public final class NEWRwNeuroAngle extends NEWRotateConstructor {
    private static final double[] VERTICAL_POINTS = {0.88, 0.70, 0.56};
    private static final double[][] HORIZONTAL_POINTS = {
        {0.0, 0.0}, {-1.0, 0.0}, {1.0, 0.0}, {0.0, -1.0}, {0.0, 1.0}
    };

    private static boolean initialized;
    private static int trackedEntityId = Integer.MIN_VALUE;
    private static int pointLockTicks;
    private static int lockedVertical;
    private static int lockedHorizontal;
    private static int noiseTicks;
    private static float wantedNoiseYaw;
    private static float wantedNoisePitch;
    private static float noiseYaw;
    private static float noisePitch;
    private static float lerpYaw;
    private static float lerpPitch;
    private static float lastYawStep;
    private static float lastPitchStep;

    public NEWRwNeuroAngle() {
        super("RW Neuro");
    }

    @Override
    public NEWAngle limitAngleChange(NEWAngle current, NEWAngle target, Vec3d ignored, Entity entity) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || entity == null || target == null) {
            resetState();
            return target == null ? current : target;
        }
        if (!initialized || trackedEntityId != entity.getId()) {
            lerpYaw = current.getYaw();
            lerpPitch = current.getPitch();
            lastYawStep = 0.0F;
            lastPitchStep = 0.0F;
            noiseYaw = noisePitch = wantedNoiseYaw = wantedNoisePitch = 0.0F;
            noiseTicks = pointLockTicks = 0;
            trackedEntityId = entity.getId();
            lockedVertical = lockedHorizontal = 0;
            initialized = true;
        }

        NEWAngle pointAngle = rotationToMultipoint(client.player.getEyePos(), entity.getBoundingBox(), target);
        updateCoherentNoise();
        float wantedYaw = pointAngle.getYaw() + noiseYaw;
        float wantedPitch = MathHelper.clamp(pointAngle.getPitch() + noisePitch, -90.0F, 90.0F);
        float yawDelta = MathHelper.wrapDegrees(wantedYaw - current.getYaw());
        float pitchDelta = MathHelper.wrapDegrees(wantedPitch - current.getPitch());
        float yawMagnitude = Math.abs(yawDelta);
        float pitchMagnitude = Math.abs(pitchDelta);
        float difference = (float) Math.hypot(yawMagnitude, pitchMagnitude);

        float yawFactor = MathHelper.clamp(0.6F + difference / 240.0F * 0.12F, 0.6F, 0.72F);
        float pitchFactor = MathHelper.clamp(yawFactor * 0.88F, 0.54F, 0.64F);
        float maxYawStep = MathHelper.clamp(28.0F + yawMagnitude * 0.18F, 30.0F, 52.0F);
        float maxPitchStep = MathHelper.clamp(16.0F + pitchMagnitude * 0.16F, 17.0F, 28.0F);
        float yawStep = MathHelper.clamp(yawDelta * yawFactor, -maxYawStep, maxYawStep);
        float pitchStep = MathHelper.clamp(pitchDelta * pitchFactor, -maxPitchStep, maxPitchStep);
        yawStep = approachStep(lastYawStep, yawStep, 24.0F);
        pitchStep = approachStep(lastPitchStep, pitchStep, 13.0F);
        if (yawMagnitude < 0.35F) yawStep = yawDelta;
        if (pitchMagnitude < 0.25F) pitchStep = pitchDelta;

        lerpYaw = current.getYaw() + yawStep;
        lerpPitch = MathHelper.clamp(current.getPitch() + pitchStep, -90.0F, 90.0F);
        lastYawStep = yawStep;
        lastPitchStep = pitchStep;
        return new NEWAngle(lerpYaw, lerpPitch);
    }

    private static NEWAngle rotationToMultipoint(Vec3d eyes, Box box, NEWAngle reference) {
        double centerX = (box.minX + box.maxX) * 0.5;
        double centerZ = (box.minZ + box.maxZ) * 0.5;
        double offsetX = (box.maxX - box.minX) * 0.24;
        double offsetZ = (box.maxZ - box.minZ) * 0.24;
        double height = box.maxY - box.minY;

        if (pointLockTicks-- <= 0) {
            double bestScore = Double.MAX_VALUE;
            int bestVertical = lockedVertical;
            int bestHorizontal = lockedHorizontal;
            for (int vertical = 0; vertical < VERTICAL_POINTS.length; vertical++) {
                double y = box.minY + height * VERTICAL_POINTS[vertical];
                for (int horizontal = 0; horizontal < HORIZONTAL_POINTS.length; horizontal++) {
                    double[] offset = HORIZONTAL_POINTS[horizontal];
                    Vec3d point = new Vec3d(centerX + offset[0] * offsetX, y, centerZ + offset[1] * offsetZ);
                    NEWAngle angle = angleTo(eyes, point);
                    double yawDifference = Math.abs(MathHelper.wrapDegrees(angle.getYaw() - lerpYaw));
                    double pitchDifference = Math.abs(MathHelper.wrapDegrees(angle.getPitch() - lerpPitch));
                    double score = Math.hypot(yawDifference, pitchDifference)
                        + vertical * 0.45 + (horizontal == 0 ? 0.0 : 0.12);
                    if (score < bestScore) {
                        bestScore = score;
                        bestVertical = vertical;
                        bestHorizontal = horizontal;
                    }
                }
            }
            lockedVertical = bestVertical;
            lockedHorizontal = bestHorizontal;
            pointLockTicks = ThreadLocalRandom.current().nextInt(5, 9);
        }

        double[] offset = HORIZONTAL_POINTS[lockedHorizontal];
        Vec3d point = new Vec3d(centerX + offset[0] * offsetX,
            box.minY + height * VERTICAL_POINTS[lockedVertical], centerZ + offset[1] * offsetZ);
        return angleTo(eyes, point);
    }

    private static NEWAngle angleTo(Vec3d from, Vec3d to) {
        Vec3d delta = to.subtract(from);
        if (delta.lengthSquared() < 1.0E-7) return new NEWAngle(lerpYaw, lerpPitch);
        float yaw = (float) Math.toDegrees(Math.atan2(-delta.x, delta.z));
        float pitch = (float) MathHelper.clamp(
            -Math.toDegrees(Math.atan2(delta.y, Math.hypot(delta.x, delta.z))), -90.0, 90.0);
        return new NEWAngle(yaw, pitch);
    }

    private static void updateCoherentNoise() {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        if (noiseTicks-- <= 0) {
            wantedNoiseYaw = random.nextFloat(-0.16F, 0.16F);
            wantedNoisePitch = random.nextFloat(-0.09F, 0.09F);
            noiseTicks = random.nextInt(8, 14);
        }
        noiseYaw += (wantedNoiseYaw - noiseYaw) * 0.14F;
        noisePitch += (wantedNoisePitch - noisePitch) * 0.12F;
    }

    private static float approachStep(float current, float target, float maxChange) {
        return current + MathHelper.clamp(target - current, -maxChange, maxChange);
    }

    public static void resetState() {
        initialized = false;
        trackedEntityId = Integer.MIN_VALUE;
        pointLockTicks = noiseTicks = 0;
        lastYawStep = lastPitchStep = 0.0F;
        noiseYaw = noisePitch = wantedNoiseYaw = wantedNoisePitch = 0.0F;
    }

    @Override
    public Vec3d randomValue() {
        return Vec3d.ZERO;
    }
}
