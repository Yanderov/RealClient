package realclient.utils.silentrot.combat;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import realclient.utils.silentrot.MinecraftAccess;
import realclient.utils.silentrot.elytra.ElytraPrediction;
import realclient.utils.silentrot.elytra.TargetIntercept;
import realclient.module.impl.combat.ElytraTarget;
import realclient.utils.silentrot.SilentRotation;
import realclient.utils.silentrot.setting.BooleanSetting;
import realclient.utils.silentrot.setting.ModeSetting;
import realclient.utils.silentrot.setting.NumberSetting;
import realclient.utils.silentrot.setting.SilentSetting;
import realclient.module.api.setting.Setting;
import net.minecraft.util.math.MathHelper;
import net.minecraft.entity.LivingEntity;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.RaycastContext.ShapeType;
import net.minecraft.world.RaycastContext.FluidHandling;
import net.minecraft.util.hit.HitResult.Type;
import net.minecraft.util.math.Vec3d;

public final class AuraAimOptions implements MinecraftAccess {

    public final NumberSetting y;

    private float jitterPitch;

    public final ModeSetting leaveMode;

    public final ModeSetting forwardMode;

    private int tick;

    public final NumberSetting xz;

    public final NumberSetting rise;

    public final BooleanSetting jitter;

    public final BooleanSetting resolver;

    public final BooleanSetting antiSwap;

    public final BooleanSetting smart;

    private Vec3d flyingVelocity;

    private double speed;

    public final NumberSetting jitterPower;

    public final BooleanSetting predict;

    private Object world;

    private Vec3d remembered;

    public final NumberSetting extra;

    private final ElytraTarget owner;

    private Vec3d point;

    public final NumberSetting x;

    private int jitterTick;

    public final NumberSetting range;

    public final NumberSetting z;

    private Vec3d leave;

    private float jitterYaw;

    private Vec3d lastLeave;

    private LivingEntity sampled;

    private boolean evading;

    private int slowTicks;

    private int grace;

    public final BooleanSetting centerY;

    public final NumberSetting stiffness;

    private final TargetIntercept math = new TargetIntercept();

    private boolean moving;

    private List<Vec3d> offsets(LivingEntity entity) {
        Vec3d deltaMovement = entity.getVelocity();
        Vec3d vector = new Vec3d(deltaMovement.x, 0.0, deltaMovement.z);
        if (vector.lengthSquared() < 1.0E-4) {
            Vec3d lookAngle = entity.getRotationVector();
            vector = new Vec3d(lookAngle.x, 0.0, lookAngle.z);
        }
        Vec3d vector2 = vector.lengthSquared() < 1.0E-6 ? new Vec3d(0.0, 0.0, 1.0) : vector.normalize();
        Vec3d vector3 = new Vec3d(-vector2.z, 0.0, vector2.x);
        double var5 = entity.isGliding() ? this.extra.getValue() : 0.0;
        double var7 = this.leaveMode.is("Кастом") ? this.x.getValue() : this.xz.getValue() + var5;
        double var9 = this.leaveMode.is("Кастом") ? this.z.getValue() + var5 : (this.leaveMode.is("Диагональный") ? var7 / Math.sqrt(2.0) : 0.0);
        if (this.leaveMode.is("Диагональный")) {
            var7 = var9;
        }
        double var11 = this.leaveMode.is("Кастом") ? this.y.getValue() : this.rise.getValue();
        ArrayList<Vec3d> vectors = new ArrayList();
        if (this.leaveMode.is("Горизонтальный")) {
            vectors.add(vector3.multiply(var7).add(0.0, var11, 0.0));
            vectors.add(vector3.multiply(-var7).add(0.0, var11, 0.0));
            vectors.add(vector2.multiply(-var7).add(0.0, var11, 0.0));
            vectors.add(vector2.multiply(var7).add(0.0, var11, 0.0));
        } else {
            vectors.add(vector3.multiply(var7).add(vector2.multiply(var9)).add(0.0, var11, 0.0));
            vectors.add(vector3.multiply(-var7).add(vector2.multiply(-var9)).add(0.0, var11, 0.0));
            vectors.add(vector3.multiply(-var7).add(vector2.multiply(var9)).add(0.0, var11, 0.0));
            vectors.add(vector3.multiply(var7).add(vector2.multiply(-var9)).add(0.0, var11, 0.0));
        }
        if (entity.isGliding()) {
            for (Vec3d vector4 : List.copyOf(vectors)) {
                if (Math.abs(vector4.y) > 0.01) {
                    vectors.add(new Vec3d(vector4.x, -Math.max(1.0, Math.abs(vector4.y) * 0.65), vector4.z));
                }
            }
        }
        return vectors;
    }

    public boolean canHit(LivingEntity entity) {
        this.sample(entity);
        Vec3d vector = ElytraPrediction.closest(mc.player.getEyePos(), entity.getBoundingBox());
        return !this.evading && 
            !mc.player.isUsingItem() && 
            mc.player.getAttackCooldownProgress(1.5F) >= 0.97F && 
            vector.distanceTo(mc.player.getEyePos()) <= 3.0 && 
            mc.world.raycast(new RaycastContext(
            mc.player.getEyePos(), 
            vector, 
            ShapeType.COLLIDER, 
            FluidHandling.NONE, 
            mc.player))
            .getType() == Type.MISS;
    }

    private void sample(LivingEntity sampled) {
        if (this.sampled != sampled || this.world != mc.world) {
            this.reset();
            this.sampled = sampled;
            this.world = mc.world;
        }
        if (this.tick != mc.player.age) {
            this.tick = mc.player.age;
            Vec3d vector = sampled.getEntityPos().subtract(sampled.lastX, sampled.lastY, sampled.lastZ);
            double speed = vector.length() * 20.0;
            if (sampled.isGliding()) {
                Vec3d flyingVelocity = sampled.getVelocity();
                this.remembered = (flyingVelocity.lengthSquared() > 1.0E-6 ? flyingVelocity : sampled.getRotationVector()).normalize();
                this.flyingVelocity = flyingVelocity;
                this.speed = speed;
                this.grace = 70;
            } else if (this.grace > 0) {
                this.grace--;
            }
            if (!(speed > 20.0) && (sampled.isGliding() || !this.antiSwap.getValue() || this.grace <= 0)) {
                if (++this.slowTicks >= 3) {
                    this.moving = false;
                    this.slowTicks = 0;
                }
            } else {
                this.moving = true;
                this.slowTicks = 0;
            }
            float attackStrengthScale = mc.player.getAttackCooldownProgress(1.5F);
            if (mc.player.isUsingItem() || attackStrengthScale <= 0.9F) {
                this.evading = true;
            } else if (attackStrengthScale >= 0.97F) {
                this.evading = false;
            }
        }
    }

    public AuraAimOptions(ElytraTarget owner) {
        this.tick = Integer.MIN_VALUE;
        this.remembered = Vec3d.ZERO;
        this.flyingVelocity = Vec3d.ZERO;
        this.lastLeave = Vec3d.ZERO;
        this.jitterTick = Integer.MIN_VALUE;
        this.owner = owner;
        this.predict = this.add(new BooleanSetting("ElytraPredict", true));
        this.smart = this.add(new BooleanSetting("Smart Predict", true));
        this.stiffness = this.add(new NumberSetting("Сила Smart Predict", 1.5, 1.0, 15.0, 0.1));
        this.forwardMode = this.add(new ModeSetting("Мод перегона", "Легитный", "Легитный", "Полный Rage"));
        this.range = this.add(new NumberSetting("Дистанция на элитрах", 30.0, 5.0, 100.0, 5.0));
        this.resolver = this.add(new BooleanSetting("ElytraAura", true));
        this.leaveMode = this.add(new ModeSetting("Мод отлёта", "Горизонтальный", "Горизонтальный", "Диагональный", "Кастом"));
        this.x = this.add(new NumberSetting("X Дистанция", 7.0, 0.0, 20.0, 1.0));
        this.y = this.add(new NumberSetting("Y Дистанция", 7.0, 0.0, 20.0, 1.0));
        this.z = this.add(new NumberSetting("Z Дистанция", 7.0, 0.0, 20.0, 1.0));
        this.xz = this.add(new NumberSetting("Дистанция XZ", 7.0, 5.0, 20.0, 1.0));
        this.rise = this.add(new NumberSetting("Дистанция Y", 7.0, 0.0, 20.0, 1.0));
        this.extra = this.add(new NumberSetting("Доп. Дистанция", 2.0, 0.0, 10.0, 1.0));
        this.jitter = this.add(new BooleanSetting("Джиттер", false));
        this.jitterPower = this.add(new NumberSetting("Сила джиттера", 1.0, 0.0, 5.0, 1.0));
        this.antiSwap = this.add(new BooleanSetting("Antiswap", false));
        this.centerY = this.add(new BooleanSetting("predict", false));
    }

    public void reset() {
        this.sampled = null;
        this.world = null;
        this.tick = Integer.MIN_VALUE;
        this.grace = this.slowTicks = 0;
        this.moving = this.evading = false;
        this.leave = this.point = null;
        this.remembered = this.flyingVelocity = this.lastLeave = Vec3d.ZERO;
        this.jitterYaw = this.jitterPitch = 0.0F;
        this.jitterTick = Integer.MIN_VALUE;
        this.math.reset();
    }

    private <S extends Setting<?>> S add(S setting) {
        ((SilentSetting) setting).visibleWhen(this.owner::isBravo);
        return this.owner.addBravo((S) setting);
    }

    public Vec3d aimPoint(LivingEntity entity) {
        if (this.active() && entity != null && entity.isAlive() && entity.getEntityWorld() == mc.world) {
            this.sample(entity);
            if (this.resolver.getValue()) {
                if (this.evading && this.leave == null) {
                    for (Vec3d lastLeave : this.offsets(entity)) {
                        Vec3d leave = entity.getEyePos().add(lastLeave);
                        if (leave.y > -64.0 && leave.y < 400.0 && !lastLeave.equals(this.lastLeave)) {
                            this.leave = leave;
                            this.lastLeave = lastLeave;
                            break;
                        }
                    }
                }
                if (!this.evading) {
                    this.leave = null;
                }
                return this.evading && 
                    this.leave != null ? (this.point = this.leave) : (this.point = new Vec3d(entity.getX() + MathHelper.clamp(mc.player.getX() - entity.getX(), (double) (-entity.getWidth() / 2.0F), (double) (entity.getWidth() / 2.0F)), entity.getEyeY(), entity.getZ() + MathHelper.clamp(mc.player.getZ() - entity.getZ(), (double) (-entity.getWidth() / 2.0F), (double) (entity.getWidth() / 2.0F))));
            } else {
                boolean var2 = entity.isGliding() || this.antiSwap.getValue() && this.grace > 0;
                if (this.predict.getValue() && this.moving && var2) {
                    Vec3d vector = !entity.isGliding() && 
                        this.grace > 0 && 
                        this.antiSwap.getValue() ? this.remembered : (this.forwardMode.is("Легитный") ? entity.getRotationVector() : Vec3d.fromPolar(ElytraPrediction.pitch(entity), ElytraPrediction.yaw(entity)));
                    Vec3d eyePosition = entity.getEyePos();
                    if (this.smart.getValue()) {
                        Vec3d vector2 = !entity.isGliding() ? this.flyingVelocity : entity.getEntityPos()
                            .subtract(entity.lastX, entity.lastY, entity.lastZ);
                        this.point = this.math.point(
                            mc.player.getEyePos(), 
                            eyePosition, 
                            vector2, 
                            vector.normalize(), 
                            this.speed, 
                            mc.player.getVelocity()
                            .length(), 
                            this.stiffness.getValue(), 
                            this.owner.bravoStrength.getValue(), 
                            mc.player.age);
                    } else {
                        this.point = eyePosition.add(vector.normalize()
                            .multiply(this.owner.bravoStrength.getValue() + 2.0))
                            .add(0.0, mc.player.getStandingEyeHeight(), 0.0);
                    }
                    if (this.centerY.getValue()) {
                        this.point = new Vec3d(this.point.x, entity.getY() + entity.getHeight() / 2.0F, this.point.z);
                    }
                    return this.point;
                } else {
                    return this.point = entity.getBoundingBox().getCenter();
                }
            }
        } else {
            this.reset();
            return null;
        }
    }

    public boolean active() {
        return this.owner.isEnabled() && this.owner.isBravo() && mc.player != null && mc.world != null && mc.player.isGliding();
    }

    public void rotate(LivingEntity entity) {
        Vec3d vector = this.aimPoint(entity);
        if (vector != null) {
            Vec3d vector2 = vector.subtract(mc.player.getEyePos());
            float var4 = (float) Math.toDegrees(Math.atan2(vector2.z, vector2.x)) - 90.0F;
            float var5 = (float) (-Math.toDegrees(Math.atan2(vector2.y, Math.hypot(vector2.x, vector2.z))));
            float var6 = SilentRotation.isActive() ? SilentRotation.getServerYaw() : mc.player.getYaw();
            float var7 = SilentRotation.isActive() ? SilentRotation.getServerPitch() : mc.player.getPitch();
            if (this.jitterTick != mc.player.age) {
                this.jitterTick = mc.player.age;
                if (this.jitter.getValue() && entity.isGliding() && this.jitterPower.getValue() > 0.0) {
                    double var8 = this.jitterPower.getValue();
                    this.jitterYaw = this.jitterYaw + ((float) ThreadLocalRandom.current()
                        .nextDouble(-var8, var8) - this.jitterYaw) * 0.45F;
                    this.jitterPitch = this.jitterPitch + ((float) ThreadLocalRandom.current()
                        .nextDouble(-var8 * 0.65, var8 * 0.65) - this.jitterPitch) * 0.45F;
                } else {
                    this.jitterYaw = this.jitterPitch = 0.0F;
                }
            }
            SilentRotation.setRotation(var6 + MathHelper.clamp(MathHelper.wrapDegrees(var4 - var6), -180.0F, 180.0F) + this.jitterYaw, MathHelper.clamp(var7 + MathHelper.clamp(MathHelper.wrapDegrees(var5 - var7), -90.0F, 90.0F), -89.9F, 89.9F) + this.jitterPitch);
        }
    }
}
