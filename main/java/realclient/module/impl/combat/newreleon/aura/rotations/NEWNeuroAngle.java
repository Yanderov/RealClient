package realclient.module.impl.combat.newreleon.aura.rotations;

import java.util.Random;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import realclient.module.impl.combat.newreleon.NEWAttackAura;
import realclient.module.impl.combat.newreleon.aura.NEWAngle;
import realclient.module.impl.combat.newreleon.aura.impl.NEWRotateConstructor;

/**
 * Neuro rotation ported from RealClient (decompiled): the aura wrapper steps
 * toward a cached angle from NeuroManager — pattern-patrol aim points with
 * lead prediction, OU jitter/wander noise, proximity dip and an engagement
 * ramp from the real camera angles. The ML sequence/GMM layer of the original
 * starts empty on a fresh client and only adds noise terms; the patrol+OU
 * core is reproduced here (the (0,0) ML fallback), recording/training omitted.
 */
public class NEWNeuroAngle extends NEWRotateConstructor {

    private static final class OU {
        float theta;
        float sigma;
        float value;

        OU(float theta, float sigma) {
            this.theta = theta;
            this.sigma = sigma;
        }

        float advance(double dt, Random rng) {
            value += (float) (-theta * value * dt + sigma * Math.sqrt(dt) * rng.nextGaussian());
            value = MathHelper.clamp(value, -8.0F, 8.0F);
            return value;
        }
    }

    private static final class NeuroManager {
        int pointCount = 100;
        String pattern = "Облако";
        int aimTicks = 1;
        long patrolTimeMin = 300L;
        long patrolTimeMax = 800L;
        float yawJitterSpeed = 1.0F;
        float yawJitterAmount = 1.0F;
        float pitchJitterSpeed = 1.0F;
        float pitchJitterAmount = 1.0F;
        boolean deterministic;
        int sequenceLength = 24;

        private final Random rng = new Random();
        private final OU ouYaw = new OU(0.7F, 1.6F);
        private final OU ouPitch = new OU(0.9F, 1.1F);
        private final OU ouWanderX = new OU(0.5F, 0.06F);
        private final OU ouWanderY = new OU(0.6F, 0.04F);

        private int targetId = Integer.MIN_VALUE;
        private float[] pointsX = new float[0];
        private float[] pointsY = new float[0];
        private int curIdx;
        private int nextIdx;
        private long transitionStart;
        private long transitionDuration = 300L;
        private float lastOffX;
        private float lastOffY;
        private long holdAfterHitUntil;
        private float anchorBias;
        private long lockTime;
        private long lockRampMs = 350L;
        private long lastOuTick;
        private String appliedPattern;
        private int appliedPointCount = -1;
        private boolean patternDirty;

        void applySettings(int points, String patternName, long minMs, long maxMs,
                           float yawSpeed, float yawAmount, float pitchSpeed, float pitchAmount,
                           int seqLen, boolean det) {
            pointCount = Math.max(1, points);
            patrolTimeMin = Math.max(0L, minMs);
            patrolTimeMax = Math.max(patrolTimeMin + 1L, maxMs);
            yawJitterSpeed = Math.max(0.0F, yawSpeed);
            yawJitterAmount = Math.max(0.0F, yawAmount);
            pitchJitterSpeed = Math.max(0.0F, pitchSpeed);
            pitchJitterAmount = Math.max(0.0F, pitchAmount);
            sequenceLength = Math.max(1, seqLen);
            deterministic = det;
            if (appliedPointCount != pointCount || appliedPattern == null
                    || !appliedPattern.equals(patternName)) {
                patternDirty = true;
            }
            pattern = patternName;
            appliedPattern = patternName;
            appliedPointCount = pointCount;
        }

        void notifyHit() {
            holdAfterHitUntil = System.currentTimeMillis() + 60L + rng.nextInt(120);
        }

        float engagement(long now) {
            float t = MathHelper.clamp((now - lockTime) / (float) Math.max(1L, lockRampMs), 0.0F, 1.0F);
            return t * t * (3.0F - 2.0F * t);
        }

        private void regeneratePoints() {
            int n = Math.max(1, pointCount);
            pointsX = new float[n];
            pointsY = new float[n];
            double phase = rng.nextDouble() * Math.PI * 2.0;
            switch (pattern) {
                case "Круг" -> {
                    for (int i = 0; i < n; i++) {
                        double a = phase + (double) i / n * Math.PI * 2.0;
                        pointsX[i] = (float) (Math.cos(a) * 0.22);
                        pointsY[i] = (float) (Math.sin(a) * 0.22);
                    }
                }
                case "Овал" -> {
                    for (int i = 0; i < n; i++) {
                        double a = phase + (double) i / n * Math.PI * 2.0;
                        pointsX[i] = (float) (Math.cos(a) * 0.18);
                        pointsY[i] = (float) (Math.sin(a) * 0.26);
                    }
                }
                case "Ромб" -> {
                    float[][] corners = {{0.24F, 0.0F}, {0.0F, 0.26F}, {-0.24F, 0.0F}, {0.0F, -0.26F}};
                    int perSide = Math.max(1, n / 4);
                    for (int i = 0; i < n; i++) {
                        int side = (i / perSide) % 4;
                        float t = (i % perSide) / (float) perSide;
                        pointsX[i] = MathHelper.lerp(t, corners[side][0], corners[(side + 1) % 4][0]);
                        pointsY[i] = MathHelper.lerp(t, corners[side][1], corners[(side + 1) % 4][1]);
                    }
                }
                case "Восьмёрка" -> {
                    for (int i = 0; i < n; i++) {
                        double a = phase + (double) i / n * Math.PI * 2.0;
                        pointsX[i] = (float) (Math.sin(a) * 0.24);
                        pointsY[i] = (float) (Math.sin(2.0 * a) * 0.2);
                    }
                }
                case "Спираль" -> {
                    for (int i = 0; i < n; i++) {
                        double t = n <= 1 ? 0.0 : (double) i / (n - 1);
                        double a = phase + t * 2.5 * Math.PI * 2.0;
                        double r = 0.26 * t;
                        pointsX[i] = (float) (Math.cos(a) * r);
                        pointsY[i] = (float) (Math.sin(a) * r);
                    }
                }
                default -> { // Облако
                    for (int i = 0; i < n; i++) {
                        float x = (float) (rng.nextGaussian() * 0.13);
                        float y = (float) (rng.nextGaussian() * 0.11);
                        double r = rng.nextDouble();
                        if (r < 0.25) {
                            y += 0.1F + rng.nextFloat() * 0.06F;
                        } else if (r < 0.4) {
                            y -= 0.08F + rng.nextFloat() * 0.06F;
                        }
                        pointsX[i] = x;
                        pointsY[i] = y;
                    }
                }
            }
            for (int i = 0; i < n; i++) {
                pointsX[i] = MathHelper.clamp(pointsX[i], -0.32F, 0.32F);
                pointsY[i] = MathHelper.clamp(pointsY[i], -0.22F, 0.3F);
            }
        }

        private void regenerateAimPattern(long now) {
            anchorBias = (rng.nextFloat() - 0.5F) * 0.08F;
            lockTime = now;
            lockRampMs = 100L + rng.nextInt(150);
            ouYaw.theta = 0.6F + rng.nextFloat() * 0.4F;
            ouYaw.sigma = 1.4F + rng.nextFloat() * 0.6F;
            ouYaw.value = 0.0F;
            ouPitch.theta = 0.7F + rng.nextFloat() * 0.4F;
            ouPitch.sigma = 0.9F + rng.nextFloat() * 0.5F;
            ouPitch.value = 0.0F;
            ouWanderX.theta = 0.4F + rng.nextFloat() * 0.4F;
            ouWanderX.sigma = 0.05F + rng.nextFloat() * 0.03F;
            ouWanderX.value = 0.0F;
            ouWanderY.theta = 0.5F + rng.nextFloat() * 0.4F;
            ouWanderY.sigma = 0.03F + rng.nextFloat() * 0.03F;
            ouWanderY.value = 0.0F;
            curIdx = 0;
            nextIdx = 0;
            transitionStart = now;
            transitionDuration = pickDuration();
            lastOffX = 0.0F;
            lastOffY = 0.0F;
            lastOuTick = now;
            regeneratePoints();
            patternDirty = false;
        }

        private long pickDuration() {
            return (long) ((patrolTimeMin + rng.nextDouble() * Math.max(1L, patrolTimeMax - patrolTimeMin)));
        }

        /** Returns {yaw,pitch} target angles, or null while (not) recording — never null here. */
        float[] getNeuroRotation(Entity target, NEWAngle current) {
            MinecraftClient mc = MinecraftClient.getInstance();
            if (mc.player == null) return null;
            long now = System.currentTimeMillis();
            if (target.getId() != targetId) {
                targetId = target.getId();
                regenerateAimPattern(now);
            } else if (patternDirty) {
                regeneratePoints();
                patternDirty = false;
                curIdx = 0;
                nextIdx = 0;
                transitionStart = now;
                transitionDuration = pickDuration();
            }

            double dt = MathHelper.clamp((now - lastOuTick) / 1000.0, 0.001, 0.2);
            lastOuTick = now;
            float e = ouYaw.advance(dt * yawJitterSpeed, rng) * yawJitterAmount;
            float f = ouPitch.advance(dt * pitchJitterSpeed, rng) * pitchJitterAmount;
            float g = ouWanderX.advance(dt, rng);
            float h = ouWanderY.advance(dt, rng);

            Vec3d eye = mc.player.getEyePos();
            Vec3d tPos = target.getEntityPos();
            Vec3d anchor = new Vec3d(tPos.x,
                    tPos.y - 0.16 - target.getEyeHeight(target.getPose()) * 0.05 + anchorBias,
                    tPos.z);
            Vec3d relVel = target.getVelocity().subtract(mc.player.getVelocity().multiply(0.5));
            double lead = MathHelper.clamp(eye.distanceTo(tPos) * 0.15, 0.0, 3.0);
            Vec3d predicted = anchor.add(relVel.x * lead, relVel.y * 0.4 * lead, relVel.z * lead);

            float wHalf = Math.max(0.15F, target.getWidth() * 0.5F);
            float hHalf = Math.max(0.4F, target.getHeight() * 0.5F);
            float oX = Math.min(0.32F, wHalf * 0.45F);
            float oY = Math.min(0.3F, hHalf * 0.35F);

            float[] baseAngles = anglesTo(eye, predicted);
            float baseYaw = baseAngles[0];
            float basePitch = baseAngles[1];
            float ba = Math.min(
                    MathHelper.clamp(1.0F - Math.abs(MathHelper.wrapDegrees(baseYaw - current.getYaw())) / 5.0F, 0.0F, 1.0F),
                    MathHelper.clamp(1.0F - Math.abs(basePitch - current.getPitch()) / 3.5F, 0.0F, 1.0F));
            float x = ba * ba * (3.0F - 2.0F * ba);

            float offX;
            float offY;
            int n = Math.max(1, pointsX.length);
            if (now < holdAfterHitUntil) {
                offX = lastOffX + g;
                offY = lastOffY + h;
            } else {
                long elapsed = now - transitionStart;
                if (elapsed >= transitionDuration) {
                    Vec3d toPlayer = mc.player.getEntityPos().subtract(tPos);
                    double fwdLen = Math.hypot(toPlayer.x, toPlayer.z);
                    Vec3d fwd = fwdLen < 1e-4 ? new Vec3d(0, 0, 1)
                            : new Vec3d(toPlayer.x / fwdLen, 0, toPlayer.z / fwdLen);
                    Vec3d right = new Vec3d(-fwd.z, 0, fwd.x);
                    double bc = relVel.x * right.x + relVel.z * right.z;
                    double bd = relVel.y;
                    double be = Math.hypot(relVel.x, relVel.z);
                    if (!"Облако".equals(pattern)) {
                        int step = bc >= 0.0 ? 1 : -1;
                        nextIdx = Math.floorMod(curIdx + step, n);
                    } else {
                        int candidates = be > 0.05 ? 8 : 1;
                        int bestIdx = curIdx;
                        double bestScore = Double.NEGATIVE_INFINITY;
                        for (int c = 0; c < candidates; c++) {
                            int cand = rng.nextInt(n);
                            double score;
                            if (be > 0.05) {
                                score = pointsX[cand] * Math.signum(bc) * Math.min(1.0, be * 6.0)
                                        + pointsY[cand] * Math.signum(bd) * Math.min(0.5, Math.abs(bd) * 4.0);
                            } else {
                                score = rng.nextDouble();
                            }
                            if (score > bestScore) {
                                bestScore = score;
                                bestIdx = cand;
                            }
                        }
                        nextIdx = bestIdx;
                    }
                    double speedScale = 1.0 - 0.45 * Math.min(1.0, be / 0.5);
                    transitionDuration = Math.max(1L, (long) (pickDuration() * speedScale));
                    transitionStart = now;
                    elapsed = 0L;
                    curIdx = nextIdx;
                }
                float t = transitionDuration <= 0L ? 1.0F
                        : MathHelper.clamp(elapsed / (float) transitionDuration, 0.0F, 1.0F);
                float smooth = t * t * (3.0F - 2.0F * t);
                offX = MathHelper.lerp(smooth, pointsX[curIdx % n], pointsX[nextIdx % n]) + g;
                offY = MathHelper.lerp(smooth, pointsY[curIdx % n], pointsY[nextIdx % n]) + h;
                lastOffX = offX;
                lastOffY = offY;
            }

            if (x > 0.0F) {
                float dip = -Math.min(0.06F, hHalf * 0.18F);
                offY = offY * (1.0F - x) + (dip + h * 0.25F) * x;
                lastOffY = lastOffY * (1.0F - x * 0.5F) + dip * x * 0.5F;
            }

            float cg = offX * (oX / 0.32F);
            float ch = offY * (oY / 0.3F);

            float fallCrit = (float) MathHelper.clamp((mc.player.fallDistance - 0.55) * 3.5, 0.0, 1.0);
            if (fallCrit > 0.0F) {
                cg *= 1.0F - fallCrit * 0.85F;
                ch = ch * (1.0F - fallCrit * 0.75F)
                        + (-0.04F * Math.min(0.06F, hHalf * 0.18F) / 0.06F) * fallCrit * 0.75F;
            }

            Vec3d toPlayer = mc.player.getEntityPos().subtract(predicted);
            double basisLen = Math.hypot(toPlayer.x, toPlayer.z);
            Vec3d right2 = basisLen < 1e-4 ? new Vec3d(1, 0, 0)
                    : new Vec3d(-toPlayer.z / basisLen, 0, toPlayer.x / basisLen);
            Vec3d aimPoint = predicted.add(right2.multiply(cg)).add(0, ch, 0);
            float[] aimAngles = anglesTo(eye, aimPoint);
            float cu = aimAngles[0];
            float cv = aimAngles[1];

            float fScaled = f;
            if (x > 0.0F) fScaled *= 1.0F - 0.85F * x;
            double distXZ = Math.hypot(tPos.x - eye.x, tPos.z - eye.z);
            double dist3d = eye.distanceTo(tPos);
            float bu = 0.5F * (float) Math.toDegrees(Math.atan2(wHalf, Math.max(0.5, distXZ)));
            float bv = 0.5F * (float) Math.toDegrees(Math.atan2(hHalf, Math.max(1.0, dist3d)));
            float bw = MathHelper.clamp(e * 0.55F, -bu, bu);
            float bx = MathHelper.clamp(fScaled * 0.55F, -bv, bv);
            if (fallCrit > 0.0F) {
                bw *= 1.0F - 0.9F * fallCrit;
                bx *= 1.0F - 0.9F * fallCrit;
            }

            float targetYaw = cu + bw;
            float targetPitch = MathHelper.clamp(cv + bx, -89.9F, 89.9F);
            float df = engagement(now);
            float realYaw = mc.player.getYaw();
            float realPitch = mc.player.getPitch();
            float outYaw = MathHelper.wrapDegrees(realYaw
                    + MathHelper.wrapDegrees(targetYaw - realYaw) * df);
            float outPitch = MathHelper.clamp(realPitch + (targetPitch - realPitch) * df, -89.9F, 89.9F);
            return new float[]{outYaw, outPitch};
        }

        private static float[] anglesTo(Vec3d eye, Vec3d point) {
            double dx = point.x - eye.x;
            double dy = point.y - eye.y;
            double dz = point.z - eye.z;
            float yaw = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0);
            float pitch = MathHelper.clamp(
                    (float) -Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz))), -89.9F, 89.9F);
            return new float[]{yaw, pitch};
        }
    }

    private final NEWAttackAura aura;
    private final NeuroManager manager = new NeuroManager();
    private final Random random = new Random();

    private int cachedTargetId = Integer.MIN_VALUE;
    private float[] cached;
    private int counter;
    private float speedRand = 1.0F;
    private float freqRatio = 1.7F;
    private float slowRand = 0.35F;
    private double phaseFast;
    private double phaseSlow;
    private long nextFast;
    private long nextSlow;

    public NEWNeuroAngle(NEWAttackAura aura) {
        super("Neuro");
        this.aura = aura;
    }

    public void notifyHit() {
        manager.notifyHit();
    }

    @Override
    public NEWAngle limitAngleChange(NEWAngle currentAngle, NEWAngle targetAngle, Vec3d vec3d, Entity entity) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (entity == null || client.player == null || aura == null) return targetAngle;

        manager.applySettings(
                aura.neuroPoints.getValue().intValue(),
                aura.neuroPattern.getValue(),
                aura.neuroPatrolMin.getValue().longValue(),
                aura.neuroPatrolMax.getValue().longValue(),
                aura.neuroYawJitterSpeed.getValue().floatValue(),
                aura.neuroYawJitterAmount.getValue().floatValue(),
                aura.neuroPitchJitterSpeed.getValue().floatValue(),
                aura.neuroPitchJitterAmount.getValue().floatValue(),
                aura.neuroSeqLength.getValue().intValue(),
                aura.neuroDeterministic.getValue());

        if (entity.getId() != cachedTargetId) {
            cachedTargetId = entity.getId();
            cached = null;
            counter = 0;
        }
        int aimTicks = Math.max(1, aura.neuroAimTicks.getValue().intValue());
        if (cached == null || counter % aimTicks == 0) {
            cached = manager.getNeuroRotation(entity, currentAngle);
        }
        counter++;

        if (cached == null) {
            return new NEWAngle(client.player.getYaw(), client.player.getPitch());
        }

        long now = System.currentTimeMillis();
        float h = MathHelper.wrapDegrees(cached[0] - currentAngle.getYaw());
        float j = cached[1] - currentAngle.getPitch();
        float k = Math.abs(h);
        float l = Math.abs(j);
        if (k < 0.0001F && l < 0.0001F) return currentAngle;

        double d = client.player.getEyePos().distanceTo(entity.getEntityPos());
        double e = aura.attackRange.getValue();
        double o = MathHelper.clamp((d - 1.8) / Math.max(0.2, e - 1.8), 0.0, 1.0);
        double q = 0.65 + 0.4 * Math.sqrt(o);
        double t1 = Math.pow(MathHelper.clamp(k / 20.0, 0.06, 1.0), 0.55);
        double t2 = Math.pow(MathHelper.clamp(l / 14.0, 0.06, 1.0), 0.55);

        if (now >= nextFast) {
            speedRand = 0.65F + random.nextFloat() * 1.1F;
            freqRatio = 1.3F + random.nextFloat() * 1.4F;
            nextFast = now + 140L + (long) (random.nextDouble() * 240.0);
        }
        if (now >= nextSlow) {
            slowRand = 0.22F + random.nextFloat() * 0.45F;
            nextSlow = now + 900L + (long) (random.nextDouble() * 2200.0);
        }
        phaseFast += 0.06 * speedRand;
        phaseSlow += 0.012 * slowRand;
        if (phaseFast > Math.PI * 2.0) phaseFast -= Math.PI * 2.0;
        if (phaseSlow > Math.PI * 2.0) phaseSlow -= Math.PI * 2.0;

        float yawMul = MathHelper.clamp(
                (float) (1.05 + 0.3 * (Math.sin(phaseFast) + 0.55 * Math.sin(phaseFast * freqRatio + 0.35))
                        + 0.12 * Math.sin(phaseSlow)),
                0.65F, 1.45F);
        float pitchMul = MathHelper.clamp(
                (float) (1.05 + 0.24 * Math.sin(phaseFast * 0.83 + 1.7) + 0.12 * Math.sin(phaseSlow * 1.4 + 0.6)),
                0.65F, 1.4F);

        float fracY = MathHelper.clamp((float) (q * t1 * yawMul), 0.0F, 0.98F);
        float fracP = MathHelper.clamp((float) (q * t2 * pitchMul), 0.0F, 0.96F);
        float stepY = Math.min(k * fracY + 0.55F, k);
        float stepP = Math.min(l * fracP + 0.35F, l);
        float newYaw = currentAngle.getYaw() + Math.signum(h) * stepY;
        float newPitch = MathHelper.clamp(currentAngle.getPitch() + Math.signum(j) * stepP, -89.9F, 89.9F);

        float gcd = NEWReallyWorldAngle.mouseStep();
        if (gcd > 0.0F) {
            newYaw -= (newYaw - currentAngle.getYaw()) % gcd;
            newPitch -= (newPitch - currentAngle.getPitch()) % gcd;
        }
        return new NEWAngle(newYaw, newPitch);
    }

    @Override
    public Vec3d randomValue() {
        return Vec3d.ZERO;
    }
}
