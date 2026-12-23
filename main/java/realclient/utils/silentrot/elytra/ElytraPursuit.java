package realclient.utils.silentrot.elytra;

import realclient.utils.silentrot.MinecraftAccess;
import realclient.utils.silentrot.elytra.ElytraInterceptPlanner.Boost;
import realclient.utils.silentrot.elytra.ElytraInterceptPlanner.BoostModel;
import realclient.utils.silentrot.elytra.ElytraInterceptPlanner.Flight;
import realclient.utils.silentrot.elytra.ElytraInterceptPlanner.Motion;
import realclient.utils.silentrot.elytra.ElytraInterceptPlanner.MotionTracker;
import realclient.utils.silentrot.elytra.ElytraInterceptPlanner.Plan;
import realclient.event.render.EventRender3D;
import realclient.zenith.ZWorldRender;
import realclient.utils.silentrot.event.FireworkBoostEvent;
import realclient.module.impl.combat.newreleon.NEWAttackAura;
import realclient.module.impl.combat.ElytraTarget;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.RaycastContext.ShapeType;
import net.minecraft.world.RaycastContext.FluidHandling;
import net.minecraft.util.math.Box;
import net.minecraft.util.hit.HitResult.Type;
import net.minecraft.util.math.Vec3d;

public final class ElytraPursuit implements MinecraftAccess {

    private static Vec3d chasePoint;

    private static Entity rocket;

    public static Vec3d leaveVec = Vec3d.ZERO;

    public static LivingEntity target;

    public static double value2;

    private static ClientPlayerEntity sampledPlayer;

    public static Vec3d lastVec = Vec3d.ZERO;

    public static Vec3d pos = Vec3d.ZERO;

    private static int rocketAge;

    private static LivingEntity sampledTarget;

    public static Vec3d vector = Vec3d.ZERO;

    private static int boostTick;

    private static final MotionTracker MOTION = new MotionTracker();

    public static boolean blockPos;

    public static boolean defensiveActive;

    private static int solvedTick = Integer.MIN_VALUE;

    private static ClientPlayerEntity boostedPlayer;

    private static Object sampledLevel;

    private ElytraPursuit() {
    }

    public static Vec3d getVector3d(LivingEntity entity, LivingEntity entity2) {
        ElytraTarget elytraTargetModule = ElytraTarget.INSTANCE;
        if (entity != null && entity2 != null && mc.player != null && elytraTargetModule != null && elytraTargetModule.isEnabled()) {
            boolean var3 = mc.player.isGliding() && entity2.isGliding();
            Vec3d vector;
            boolean blockPos2;
            if (var3) {
                if (elytraTargetModule.usesNewPredictor()) {
                    Vec3d chasePoint = getChasePoint(mc.player, entity2);
                    if (chasePoint == null) {
                        blockPos = false;
                        return entity2.getBoundingBox().getCenter().subtract(entity.getEyePos());
                    }
                }
                blockPos2 = true;
                Vec3d vector2 = elytraTargetModule.usesNewPredictor() ? pos : pos.add(entity2.getRotationVec(1.0F).normalize().multiply(2.0));
                vector = new Vec3d(vector2.x - entity.getX(), vector2.y - entity.getY(), vector2.z - entity.getZ());
            } else {
                blockPos2 = false;
                double var15 = entity2.getWidth() / 2.0F;
                double var8 = MathHelper.clamp(entity2.getEyeY() - entity2.getY(), 0.0, entity2.getHeight() - (mc.player.isGliding() ? 0.0 : 0.5));
                double var10 = MathHelper.clamp(mc.player.getX() - entity2.getX(), -var15, var15);
                double var12 = MathHelper.clamp(mc.player.getZ() - entity2.getZ(), -var15, var15);
                vector = new Vec3d(entity2.getX() - mc.player.getX() + var10, entity2.getY() - mc.player.getEyeY() + var8, entity2.getZ() - mc.player.getZ() + var12);
            }
            blockPos = blockPos2;
            return vector;
        } else {
            blockPos = false;
            return Vec3d.ZERO;
        }
    }

    public static void setVector(Vec3d vector2) {
        vector = vector2;
    }

    public static void renderPredictCube(EventRender3D event, ElytraTarget elytraTargetModule) {
        MinecraftClient client = mc;
        if (client.player != null && client.world != null && client.worldRenderer != null) {
            if (elytraTargetModule != null && elytraTargetModule.isEnabled()) {
                if (elytraTargetModule.predictCube.getValue()) {
                    if (client.player.isGliding()) {
                        NEWAttackAura enabled = NEWAttackAura.getInstance();
                        if (enabled != null && enabled.isEnabled()) {
                            LivingEntity target = enabled.getTarget();
                            if (target instanceof LivingEntity && target.isGliding()) {
                                if (elytraTargetModule.shouldTarget(target)) {
                                    if (!elytraTargetModule.isRwNew() || elytraTargetModule.rwNew().isPredicting(target)) {
                                        if (elytraTargetModule.usesNewPredictor()) {
                                            Vec3d chasePoint = getChasePoint(client.player, target);
                                            if (chasePoint == null) {
                                                return;
                                            }
                                            pos = elytraTargetModule.isRwNew() ? elytraTargetModule.rwNew()
                                                .renderPosition(event.getTickDelta()) : chasePoint;
                                        }
                                        if (pos != null && !pos.equals(Vec3d.ZERO)) {
                                            Box bounds = new Box(
                                                pos.x - 0.35, 
                                                pos.y - 0.35, 
                                                pos.z - 0.35, 
                                                pos.x + 0.35, 
                                                pos.y + 0.35, 
                                                pos.z + 0.35);
                                            int var6 = (int) elytraTargetModule.predictFillAlpha.getValue().doubleValue();
                                            int color = var6 << 24 | 65416;
                                            ZWorldRender.queue(bounds, color);
                                            ZWorldRender.flush(event);
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    public static void processTargetLogic(ElytraTarget elytraTargetModule) {
        if (target != null && elytraTargetModule != null) {
            if (elytraTargetModule.usesNewPredictor()) {
                Vec3d chasePoint = getChasePoint(mc.player, target);
                pos = chasePoint == null ? Vec3d.ZERO : chasePoint;
                blockPos = chasePoint != null;
                if (chasePoint != null) {
                    updateDistances(chasePoint);
                }
            } else {
                resetPursuit();
                float predictDistance = elytraTargetModule.getPredictDistance();
                Vec3d eyePosition = target.getEyePos();
                Vec3d vector = target.getRotationVec(1.0F).normalize();
                pos = eyePosition.add(vector.multiply(predictDistance));
                float var4 = predictDistance < 4.0F ? 0.0F : predictDistance - 3.0F;
                updateDistances(eyePosition.add(vector.multiply(var4)));
            }
        }
    }

    public static void resetState() {
        resetPursuit();
        boostedPlayer = null;
        rocket = null;
        target = null;
        value2 = 0.0;
        defensiveActive = false;
        leaveVec = Vec3d.ZERO;
        lastVec = Vec3d.ZERO;
        pos = Vec3d.ZERO;
        vector = Vec3d.ZERO;
        blockPos = false;
    }

    public static void updateDistances(Vec3d vector) {
        if (mc.player != null && target != null) {
            float var1 = (float) vector.distanceTo(mc.player.getEyePos());
            float var2 = mc.player.distanceTo(target);
            value2 = blockPos ? var1 : var2;
        }
    }

    private static void resetPursuit() {
        MOTION.reset();
        sampledTarget = null;
        sampledPlayer = null;
        sampledLevel = null;
        chasePoint = null;
        solvedTick = Integer.MIN_VALUE;
    }

    public static void observeRocket(ClientPlayerEntity boostedPlayer2, Entity rocket2, FireworkBoostEvent event) {
        ElytraTarget elytraTargetModule = ElytraTarget.INSTANCE;
        if (elytraTargetModule != null && elytraTargetModule.isEnabled() && elytraTargetModule.usesNewPredictor()) {
            boostedPlayer = boostedPlayer2;
            rocket = rocket2;
            boostTick = boostedPlayer2.age;
            rocketAge = event.getFireworkAge();
        }
    }

    public static void updateDefensiveState(LivingEntity entity) {
        defensiveActive = false;
    }

    public static Vec3d getChasePoint(ClientPlayerEntity sampledPlayer2, LivingEntity sampledTarget2) {
        ElytraTarget enabled = ElytraTarget.active();
        SmartElytraTargeting smartElytraTargeting = SmartElytraTargeting.active();
        if (smartElytraTargeting != null) {
            return smartElytraTargeting.flightActive() && 
                sampledTarget2 != null ? smartElytraTargeting.aimPoint(sampledTarget2, sampledTarget2.getBoundingBox()
                .getCenter()) : null;
        } else if (enabled != null && enabled.isBravo()) {
            return enabled.isEnabled() && 
                sampledPlayer2 != null && 
                sampledTarget2 != null && 
                mc.world != null && 
                enabled.shouldTarget(sampledTarget2) && 
                sampledTarget2.getEntityWorld() == mc.world ? enabled.bravo()
                .aimPoint(sampledTarget2) : null;
        } else if (enabled != null && 
            enabled.usesNewPredictor() && 
            enabled.shouldTarget(sampledTarget2) && 
            sampledPlayer2 != null && 
            mc.world != null && 
            sampledTarget2.getEntityWorld() == mc.world) {
            if (sampledTarget != sampledTarget2 || sampledPlayer != sampledPlayer2 || sampledLevel != mc.world) {
                resetPursuit();
                sampledTarget = sampledTarget2;
                sampledPlayer = sampledPlayer2;
                sampledLevel = mc.world;
            }
            if (solvedTick == sampledPlayer2.age) {
                return chasePoint;
            } else {
                solvedTick = sampledPlayer2.age;
                Vec3d center = sampledTarget2.getBoundingBox().getCenter();
                Vec3d vector = sampledTarget2.getEntityPos().subtract(new Vec3d(sampledTarget2.lastX, sampledTarget2.lastY, sampledTarget2.lastZ));
                Motion motion = MOTION.sample(sampledTarget2.age, center, vector);
                Vec3d eyePosition = sampledPlayer2.getEyePos();
                double gravity = sampledPlayer2.hasNoGravity() ? 0.0 : sampledPlayer2.getFinalGravity();
                if (sampledPlayer2.hasStatusEffect(StatusEffects.SLOW_FALLING) && sampledPlayer2.getVelocity().y <= 0.0) {
                    gravity = Math.min(gravity, 0.01);
                }
                boolean var10 = boostedPlayer == sampledPlayer2 && 
                    rocket != null && 
                    !rocket.isRemoved() && 
                    sampledPlayer2.age >= boostTick && 
                    sampledPlayer2.age - boostTick <= 2;
                BoostModel boostModel = (var2x, var3x, var4x) -> {
                    if (var10 && var4x <= 10) {
                        FireworkBoostEvent event = new FireworkBoostEvent(1.5F, 1.5F, rocketAge + var4x);
                        return event.isCancelled() ? null : new Boost(event.getMovementSpeed(), event.getYSpeed());
                    } else {
                        return null;
                    }
                };
                Plan plan = ElytraInterceptPlanner.plan(
                    new Flight(
                    eyePosition, 
                    sampledPlayer2.getVelocity(), 
                    sampledPlayer2.getYaw(), 
                    sampledPlayer2.getPitch(), 
                    gravity), 
                    center, 
                    motion, 
                    boostModel, 
                    vector2 -> mc.world.raycast(new RaycastContext(
                    eyePosition, 
                    vector2, 
                    ShapeType.COLLIDER, 
                    FluidHandling.NONE, 
                    sampledPlayer2))
                    .getType() == Type.MISS);
                chasePoint = plan.point();
                pos = chasePoint == null ? Vec3d.ZERO : chasePoint;
                return chasePoint;
            }
        } else {
            resetPursuit();
            return null;
        }
    }

    public static void renderBox(EventRender3D event, Box bounds, int color) {
        MinecraftClient client = mc;
        if (client.worldRenderer != null && bounds != null) {
            ZWorldRender.queue(bounds, color);
            ZWorldRender.flush(event);
        }
    }

    public static void updateTarget(LivingEntity target2) {
        target = target2;
    }
}
