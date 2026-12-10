package vesence.module.impl.combat.newreleon.aura.rotations;

import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import vesence.module.impl.combat.newreleon.NEWAttackAura;
import vesence.module.impl.combat.newreleon.aura.NEWAngle;
import vesence.module.impl.combat.newreleon.aura.NEWAngleConnection;
import vesence.module.impl.combat.newreleon.aura.NEWMathAngle;
import vesence.module.impl.combat.newreleon.aura.impl.NEWRotateConstructor;
import vesence.module.impl.combat.newreleon.aura.neuro.NeuralRotationModel;
import vesence.module.impl.combat.newreleon.aura.neuro.NeuralRotationSampler;
import vesence.module.impl.combat.newreleon.aura.neuro.NeuroModelRepository;

/** Phobia neural rotation port, using the bundled GRU model and its trained sampler. */
public final class NEWNeuroAngle extends NEWRotateConstructor {
    private static final NeuralRotationSampler SAMPLER = new NeuralRotationSampler();
    private static final float[] STEP = new float[2];
    private static int lastTick = Integer.MIN_VALUE;
    private static int lastTargetId = Integer.MIN_VALUE;
    private static NeuralRotationModel lastModel;

    public NEWNeuroAngle() {
        super("Neuro");
    }

    @Override
    public NEWAngle limitAngleChange(NEWAngle currentAngle, NEWAngle targetAngle, Vec3d randomOffset, Entity entity) {
        NEWAttackAura aura = NEWAttackAura.getInstance();
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || entity == null || targetAngle == null || !(entity instanceof LivingEntity target)
                || aura == null || !aura.isEnabled() || NEWAngleConnection.INSTANCE.isReturning()) {
            reset();
            NEWAngle delta = NEWMathAngle.calculateDelta(currentAngle, targetAngle);
            if (Math.hypot(delta.getYaw(), delta.getPitch()) < 3.0F) return targetAngle;
            return new NEWAngle(currentAngle.getYaw() + limit(delta.getYaw(), 50.0F),
                    currentAngle.getPitch() + limit(delta.getPitch(), 30.0F));
        }
        if (client.interactionManager != null && client.interactionManager.getCurrentGameMode().getIndex() == 1) {
            reset();
            return currentAngle;
        }

        NeuralRotationModel model = NeuroModelRepository.get();
        if (model == null) return fallback(currentAngle, targetAngle);
        if (client.player.age == lastTick) return currentAngle;
        lastTick = client.player.age;

        Vec3d eyes = client.player.getEyePos();
        var bounds = target.getBoundingBox();
        // Use Aura's selected hit point. Aiming at the entity center diverged from the raycast point
        // chosen by NEWMultiPoint and caused Neuro to stop short on small or moving targets.
        float targetYaw = MathHelper.wrapDegrees(targetAngle.getYaw());
        float targetPitch = MathHelper.clamp(targetAngle.getPitch(), -90.0F, 90.0F);
        Vec3d targetCenter = bounds.getCenter();
        double horizontal = Math.max(Math.hypot(targetCenter.x - eyes.x, targetCenter.z - eyes.z), 0.05);
        float angularWidth = Math.max((float) Math.toDegrees(Math.atan2(target.getWidth() * 0.5, horizontal)), 0.5F);
        float angularHeight = Math.max((float) Math.toDegrees(Math.atan2(target.getHeight() * 0.5, horizontal)), 0.5F);
        float currentYaw = currentAngle.getYaw();
        float currentPitch = currentAngle.getPitch();

        if (target.getId() != lastTargetId || model != lastModel) {
            SAMPLER.initialize(model, currentYaw, currentPitch, targetYaw, targetPitch);
            lastTargetId = target.getId();
            lastModel = model;
        }
        float sampledError = model.sampleError(ThreadLocalRandom.current().nextFloat());
        boolean hasStep = SAMPLER.next(model, currentYaw, currentPitch, targetYaw, targetPitch,
                angularWidth, angularHeight, distanceToBox(eyes, bounds), 0.45F * sampledError,
                0.7F, 4, 1.0F, STEP);
        return hasStep
                ? new NEWAngle(currentYaw + STEP[0], MathHelper.clamp(currentPitch + STEP[1], -90.0F, 90.0F))
                : currentAngle;
    }

    private static NEWAngle fallback(NEWAngle current, NEWAngle target) {
        NEWAngle delta = NEWMathAngle.calculateDelta(current, target);
        return new NEWAngle(current.getYaw() + limit(delta.getYaw(), 40.0F),
                MathHelper.clamp(current.getPitch() + limit(delta.getPitch(), 8.0F), -90.0F, 90.0F));
    }

    private static float limit(float value, float max) {
        return (float) (max * Math.tanh(value / max));
    }

    private static double distanceToBox(Vec3d point, net.minecraft.util.math.Box box) {
        double x = Math.max(Math.max(box.minX - point.x, 0.0), point.x - box.maxX);
        double y = Math.max(Math.max(box.minY - point.y, 0.0), point.y - box.maxY);
        double z = Math.max(Math.max(box.minZ - point.z, 0.0), point.z - box.maxZ);
        return Math.sqrt(x * x + y * y + z * z);
    }

    private static void reset() {
        SAMPLER.reset();
        lastTick = Integer.MIN_VALUE;
        lastTargetId = Integer.MIN_VALUE;
        lastModel = null;
    }

    public static void resetState() {
        reset();
    }

    public static void onAttack() {
        SAMPLER.onAttack();
    }

    @Override
    public Vec3d randomValue() {
        return Vec3d.ZERO;
    }
}
