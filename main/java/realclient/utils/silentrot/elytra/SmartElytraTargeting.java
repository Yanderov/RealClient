package realclient.utils.silentrot.elytra;

import realclient.utils.silentrot.combat.CombatItemUse;
import realclient.module.impl.combat.newreleon.NEWAttackAura;
import realclient.module.impl.combat.newreleon.NEWFreeCam;
import realclient.module.impl.combat.ElytraTarget;
import realclient.utils.silentrot.SilentRotation;
import realclient.utils.silentrot.setting.BooleanSetting;
import realclient.utils.silentrot.setting.ModeSetting;
import realclient.utils.silentrot.setting.NumberSetting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.Vec3d;

public final class SmartElytraTargeting {

    private ClientPlayerEntity attackPlayer;

    private final ElytraTarget owner;

    private ClientPlayerEntity slowdownPlayer;

    private final BooleanSetting smart;

    private final BooleanSetting overtake;

    private final ModeSetting predictionMode;

    private LivingEntity slowdownTarget;

    private static final double SMART_MINIMUM_BPS = 15.0;

    private final NumberSetting detectionRange;

    private final BooleanSetting autoRocket;

    private int slowdownTick;

    private long lastRocketMillis = System.currentTimeMillis();

    public final NumberSetting attackRange;

    private final NumberSetting strength;

    private int lastAttackTick;

    private final ModeSetting attackMode;

    private final BooleanSetting slowdown;

    public boolean isEnabled() {
        return this.owner.isEnabled() && this.owner.isRwNew();
    }

    public boolean isPredicting(LivingEntity entity) {
        return this.flightActive() && this.overtake.getValue() && entity != null && entity.isGliding() && this.passesSpeedGate(entity);
    }

    private static double bps(LivingEntity entity) {
        return entity.getEntityPos().subtract(entity.lastX, entity.lastY, entity.lastZ).length() * 20.0;
    }

    public SmartElytraTargeting(ElytraTarget owner) {
        this.owner = owner;
        this.attackRange = owner.addRwNew(new NumberSetting("Дистанция атаки", 3.0, 1.0, 5.0, 0.1));
        this.detectionRange = owner.addRwNew(new NumberSetting("Дистанция обнаружения", 30.0, 15.0, 120.0, 0.1));
        this.overtake = owner.addRwNew("Элитра перегон", new BooleanSetting("Перегон", false));
        this.predictionMode = owner.addRwNew(new ModeSetting("Режим предикта", "От ротации", "От ротации", "От скорости"));
        this.strength = owner.addRwNew(new NumberSetting("Сила предикта", 3.0, 1.5, 10.0, 0.5));
        this.predictionMode.visibleWhen(() -> owner.isRwNew() && this.overtake.getValue());
        this.strength.visibleWhen(() -> owner.isRwNew() && this.overtake.getValue());
        this.attackMode = owner.addRwNew(new ModeSetting("Бить когда", "Перегнал", "Перегнал", "Всегда"));
        this.smart = owner.addRwNew(new BooleanSetting("Умный", true));
        this.slowdown = owner.addBravo(new BooleanSetting("Замедление рядом с целью", true));
        this.autoRocket = owner.addRwNew(new BooleanSetting("Автоматически использовать фейверк", true));
        this.slowdown.setChangeListener(() -> {
            this.clearSlowdown();
            owner.rwNewSettingChanged();
        });
    }

    public void tick() {
        ClientPlayerEntity player = MinecraftClient.getInstance().player;
        if (!this.flightActive() || 
            !this.slowdown.getValue() || 
            player != this.slowdownPlayer || 
            this.target() != this.slowdownTarget || 
            player.age < this.slowdownTick || 
            (long) player.age - this.slowdownTick > 1L) {
            this.clearSlowdown();
        }
        if (this.flightActive() &&
            this.target() != null &&
            this.autoRocket.getValue() &&
            !this.owner.autoFirework.getValue() &&
            System.currentTimeMillis() - this.lastRocketMillis >= 1000L) {
            CombatItemUse.use();
            this.lastRocketMillis = System.currentTimeMillis();
        }
    }

    public static SmartElytraTargeting active() {
        ElytraTarget elytraTargetModule = ElytraTarget.active();
        return elytraTargetModule != null && elytraTargetModule.isRwNew() ? elytraTargetModule.rwNew() : null;
    }

    /** Slowdown is a standalone ElytraTarget feature (all bypass modes), not tied to the rwNew predictor. */
    public static SmartElytraTargeting slowdownActive() {
        ElytraTarget elytraTargetModule = ElytraTarget.active();
        return elytraTargetModule != null && elytraTargetModule.rwNew().slowdown.getValue()
            ? elytraTargetModule.rwNew() : null;
    }

    public double detectionRange(double var1) {
        return this.flightActive() ? this.attackRange.getValue() + this.detectionRange.getValue() : var1;
    }

    public void rocketBoost(float var1, float var2) {
    }

    public void notifyFirework() {
        this.clearSlowdown();
        if (this.flightActive() && this.slowdown.getValue()) {
            ClientPlayerEntity slowdownPlayer = MinecraftClient.getInstance().player;
            LivingEntity slowdownTarget = this.target();
            if (slowdownTarget != null && 
                slowdownTarget.isAlive() && 
                !slowdownTarget.isRemoved() && 
                slowdownTarget.getEntityWorld() == slowdownPlayer.getEntityWorld()) {
                if (slowdownTarget.isGliding() || 
                    slowdownPlayer.getEyePos()
                    .distanceTo(ElytraPrediction.closest(slowdownPlayer.getEyePos(), slowdownTarget.getBoundingBox())) >= 2.6) {
                    this.slowdownPlayer = slowdownPlayer;
                    this.slowdownTarget = slowdownTarget;
                    this.slowdownTick = slowdownPlayer.age;
                }
            }
        }
    }

    public void rotate(LivingEntity entity) {
        if (this.flightActive() && entity != null) {
            MinecraftClient client = MinecraftClient.getInstance();
            ClientPlayerEntity player = client.player;
            Vec3d vector = this.aimPoint(entity, entity.getBoundingBox().getCenter()).subtract(player.getEyePos()).normalize();
            float var5 = (float) Math.toDegrees(Math.atan2(-vector.x, vector.z));
            float var6 = -((float) Math.toDegrees(Math.asin(vector.y)));
            var5 = player.getYaw() + (float) Math.clamp((double) MathHelper.wrapDegrees(var5 - player.getYaw()), -999.0, 999.0);
            var6 = MathHelper.clamp(player.getPitch() + (float) Math.clamp((double) (var6 - player.getPitch()), -999.0, 999.0), -90.0F, 90.0F);
            double var7 = client.options.getMouseSensitivity().getValue() * 0.6F + 0.2F;
            var7 = var7 * var7 * var7 * (!client.options.smoothCameraEnabled && 
                client.options.getPerspective()
                .isFirstPerson() && 
                player.isUsingSpyglass() ? 1 : 8);
            float var9 = SilentRotation.isActive() ? SilentRotation.getServerYaw() : player.getYaw();
            float var10 = SilentRotation.isActive() ? SilentRotation.getServerPitch() : player.getPitch();
            SilentRotation.apply(MathHelper.wrapDegrees(quantize(var5, var7) - var9), quantize(var6, var7) - var10);
        }
    }

    public Vec3d aimPoint(LivingEntity entity, Vec3d vector) {
        ClientPlayerEntity player = MinecraftClient.getInstance().player;
        return this.isEnabled() && 
            player != null && 
            entity != null ? this.predict(entity, entity.getEntityPos()
            .add(0.0, entity.getHeight() / 2.0F + (player.isGliding() ? 0.5F : 0.0F), 0.0)) : vector;
    }

    public boolean attackInRange(LivingEntity entity, double var2) {
        ClientPlayerEntity player = MinecraftClient.getInstance().player;
        if (this.flightActive() && entity != null) {
            Vec3d vector = this.attackMode.getValue()
                .equals("Перегнал") && 
                entity.isGliding() && 
                this.passesSpeedGate(entity) ? this.predict(entity, entity.getEntityPos()
                .add(0.0, entity.getHeight() / 2.0F, 0.0)) : entity.getEntityPos();
            float var6 = this.isPredicting(entity) ? this.attackRange.getValue().floatValue() : (float) var2;
            return player.getEntityPos().distanceTo(vector) <= var6;
        } else {
            return false;
        }
    }

    private void clearSlowdown() {
        this.slowdownPlayer = null;
        this.slowdownTarget = null;
        this.slowdownTick = 0;
    }

    public boolean attackInRange(LivingEntity entity) {
        return this.attackInRange(entity, this.attackRange.getValue());
    }

    public boolean flightActive() {
        MinecraftClient client = MinecraftClient.getInstance();
        return this.isEnabled() && 
            client.player != null && 
            client.world != null && 
            client.player.isGliding() && 
            !NEWFreeCam.isActive();
    }

    private LivingEntity target() {
        NEWAttackAura enabled = NEWAttackAura.getInstance();
        LivingEntity entity;
        if (enabled == null || !enabled.isEnabled()) {
            entity = null;
        } else {
            LivingEntity target = enabled.getTarget();
            entity = target instanceof LivingEntity ? target : null;
        }
        return entity;
    }

    public Vec3d predict(LivingEntity entity, Vec3d vector) {
        if (!this.isPredicting(entity)) {
            return vector;
        } else {
            Vec3d vector2 = this.predictionMode.getValue()
                .equals("От ротации") ? Vec3d.fromPolar(ElytraPrediction.pitch(entity), ElytraPrediction.yaw(entity))
                .multiply(this.strength.getValue()
                .floatValue()) : ElytraPrediction.predictOffset(entity, this.strength.getValue()
                .floatValue());
            return vector.add(vector2);
        }
    }

    private boolean passesSpeedGate(LivingEntity entity) {
        return !this.smart.getValue() || bps(entity) > 15.0;
    }

    public LivingEntity renderTarget() {
        return this.target();
    }

    public Vec3d applyFlightVelocity(ClientPlayerEntity player, Vec3d vector) {
        // Reworked slowdown: continuous chase cap instead of the old one-tick
        // post-firework window. While pursuing a gliding target we cap our glide
        // speed to the target's speed (+ closing headroom that shrinks near the
        // target), so instead of blowing past in one tick we ride in attack
        // range and the aura gets a hit opportunity on every cooldown.
        if (!this.slowdown.getValue()
            || !this.owner.isEnabled()
            || player == null
            || player != MinecraftClient.getInstance().player
            || !player.isGliding()
            || NEWFreeCam.isActive()) {
            return vector;
        }
        LivingEntity entity = this.target();
        if (entity == null
            || !entity.isAlive()
            || entity.isRemoved()
            || !entity.isGliding()
            || entity.getEntityWorld() != player.getEntityWorld()) {
            return vector;
        }
        Vec3d targetVelocity = entity.getVelocity();
        double targetSpeed = targetVelocity.length();
        if (targetSpeed < 1.0E-4) {
            return vector;
        }
        double distance = player.getEyePos().distanceTo(entity.getEyePos().add(targetVelocity));
        double startDist = 6.0;
        double fullDist = 2.6;
        if (distance >= startDist) {
            return vector;
        }
        double t = MathHelper.clamp((distance - fullDist) / (startDist - fullDist), 0.0, 1.0);
        double capSpeed = targetSpeed * (1.0 + t * 0.6) + 0.05;
        if (vector.length() <= capSpeed) {
            return vector;
        }
        return ElytraPrediction.flightStep(player, Vec3d.fromPolar(player.getPitch(), player.getYaw())
            .multiply(capSpeed), 1.0);
    }

    public Vec3d aim(LivingEntity entity, double var2, boolean var4) {
        return this.flightActive() && 
            entity != null ? this.aimPoint(entity, entity.getBoundingBox()
            .getCenter())
            .subtract(MinecraftClient.getInstance().player.getEyePos()) : Vec3d.ZERO;
    }

    public void reset() {
        this.clearSlowdown();
        this.attackPlayer = null;
        this.lastAttackTick = 0;
    }

    public boolean attackReady(LivingEntity entity, double var2) {
        ClientPlayerEntity player = MinecraftClient.getInstance().player;
        return player != null && 
            this.attackInRange(entity, var2) && 
            player.getAttackCooldownProgress(1.5F) > 0.92F && 
            (player != this.attackPlayer || 
            player.age < this.lastAttackTick || 
            (long) player.age - this.lastAttackTick >= 10L);
    }

    private static float quantize(float var0, double var1) {
        return (float) (Math.round(var0 / (var1 * 0.15F)) * var1) * 0.15F;
    }

    public void attacked() {
        ClientPlayerEntity attackPlayer = MinecraftClient.getInstance().player;
        if (attackPlayer != null) {
            this.attackPlayer = attackPlayer;
            this.lastAttackTick = attackPlayer.age;
        }
    }

    public Vec3d renderPosition(float var1) {
        LivingEntity entity = this.target();
        return this.owner.predictCube.getValue() && 
            entity != null && 
            this.isPredicting(entity) ? this.aimPoint(entity, entity.getBoundingBox()
            .getCenter())
            .add(new Vec3d(entity.lastX, entity.lastY, entity.lastZ).subtract(entity.getEntityPos())
            .multiply(1.0 - Math.clamp(var1, 0.0F, 1.0F))) : Vec3d.ZERO;
    }
}
