package vesence.module.impl.movement;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.network.packet.s2c.play.EntityVelocityUpdateS2CPacket;
import net.minecraft.network.packet.s2c.play.PlayerPositionLookS2CPacket;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import vesence.event.EventInit;
import vesence.event.impl.EventPacket;
import vesence.event.impl.EventUpdate;
import vesence.module.api.Category;
import vesence.module.api.IModule;
import vesence.module.api.Module;
import vesence.module.api.setting.Setting;
import vesence.module.api.setting.impl.ModeSetting;

/**
 * ElytraBooster ported from Toshiba: predicts the vanilla elytra travel step and
 * replaces it with the fastest velocity the anti-cheat would accept for the current
 * look direction (Grim math with ReallyWorld/Bravo limiters).
 */
@IModule(name = "ElytraBooster", description = "Ускоряет полёт на элитрах", category = Category.MOVEMENT, bind = -1)
@Environment(EnvType.CLIENT)
public final class ElytraBooster extends Module {

    private final ModeSetting mode = new ModeSetting("Mode", "Grim", "Grim", "ReallyWorld", "Bravo");

    private Vec3d prevVelocity;
    private float prevYaw;
    private float prevPitch;
    private boolean hasPrev;

    public ElytraBooster() {
        addSettings(new Setting[]{mode});
    }

    @Override
    public void onEnable() {
        super.onEnable();
        resetBoost();
    }

    @Override
    public void onDisable() {
        resetBoost();
        super.onDisable();
    }

    @EventInit
    public void onPacket(EventPacket event) {
        if (!event.isReceive() || mc.player == null) return;
        if (event.getPacket() instanceof PlayerPositionLookS2CPacket) {
            resetBoost();
        } else if (event.getPacket() instanceof EntityVelocityUpdateS2CPacket packet
                && packet.getEntityId() == mc.player.getId()) {
            resetBoost();
        }
    }

    @EventInit
    public void onUpdate(EventUpdate event) {
        if (mc.player == null || mc.world == null) {
            resetBoost();
            return;
        }
        if (!mc.player.isGliding()) {
            resetBoost();
            return;
        }
        Vec3d velocity = mc.player.getVelocity();
        float yaw = mc.player.getYaw();
        float pitch = mc.player.getPitch();
        if (!hasPrev) {
            this.prevVelocity = velocity;
            this.prevYaw = yaw;
            this.prevPitch = pitch;
            this.hasPrev = true;
            return;
        }

        LivingEntity auraTarget = attackTarget();
        boolean auraCanAttack = auraTarget != null && isAuraEnabled();
        if (!auraCanAttack) {
            Vec3d lookNow = Vec3d.fromPolar(pitch, yaw);
            Vec3d lookPrev = Vec3d.fromPolar(prevPitch, prevYaw);
            Vec3d boosted = grimBoost(lookNow, lookPrev, pitch);
            if (mode.is("ReallyWorld")) boosted = limitReallyWorldBoost(boosted, velocity);
            if (mode.is("Bravo")) boosted = limitBravoBoost(boosted, velocity);
            Vec3d limited = limitFireworkForTargetYaw(boosted);
            if (limited != null && Double.isFinite(limited.x) && Double.isFinite(limited.y) && Double.isFinite(limited.z)) {
                mc.player.setVelocity(limited);
            }
        }

        this.prevVelocity = velocity;
        this.prevYaw = yaw;
        this.prevPitch = pitch;
    }

    private boolean isAuraEnabled() {
        try {
            vesence.module.impl.combat.newreleon.NEWAttackAura aura =
                    vesence.Vesence.get.manager.get(vesence.module.impl.combat.newreleon.NEWAttackAura.class);
            return aura != null && aura.enable;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public LivingEntity attackTarget() {
        return vesence.module.impl.combat.newreleon.NEWAttackAura.target;
    }

    public Vec3d limitFireworkForTargetYaw(Vec3d vec) {
        Double maxSpeed = restrictedTargetSpeed();
        if (maxSpeed == null) return vec;
        return vec.lengthSquared() > 1.0E-12 ? vec.normalize().multiply(maxSpeed) : Vec3d.ZERO;
    }

    public Double restrictedTargetSpeed() {
        LivingEntity target = attackTarget();
        if (target instanceof PlayerEntity player && player.isAlive() && mc.player.isGliding()) {
            Vec3d eyePos = mc.player.getEntityPos().add(0.0, mc.player.getEyeHeight(mc.player.getPose()), 0.0);
            Vec3d center = player.getBoundingBox().getCenter();
            float yaw = (float) Math.toDegrees(Math.atan2(center.z - eyePos.z, center.x - eyePos.x)) - 90.0F;
            float diff = Math.abs(-MathHelper.wrapDegrees(yaw - mc.player.getYaw()));
            return diff <= 80.0 ? null : 1.5;
        }
        return null;
    }

    public Vec3d grimBoost(Vec3d look, Vec3d prevLook, float pitch) {
        double gravity = mc.player.getAttributeValue(net.minecraft.entity.attribute.EntityAttributes.GRAVITY);
        boolean slowFalling = mc.player.hasStatusEffect(StatusEffects.SLOW_FALLING);
        Vec3d predicted = predictElytra(prevVelocity, look, pitch, gravity, slowFalling);
        double margin = 0.05;
        Vec3d min = new Vec3d(
                fireworkMin(look.x, prevLook.x, margin),
                fireworkMin(look.y, prevLook.y, margin),
                fireworkMin(look.z, prevLook.z, margin));
        Vec3d max = new Vec3d(
                fireworkMax(look.x, prevLook.x, margin),
                fireworkMax(look.y, prevLook.y, margin),
                fireworkMax(look.z, prevLook.z, margin));
        Vec3d low = new Vec3d(
                predicted.x + Math.min(0.0, min.x - prevVelocity.x),
                predicted.y + Math.min(0.0, min.y - prevVelocity.y),
                predicted.z + Math.min(0.0, min.z - prevVelocity.z));
        Vec3d high = new Vec3d(
                predicted.x + Math.max(0.0, max.x - prevVelocity.x),
                predicted.y + Math.max(0.0, max.y - prevVelocity.y),
                predicted.z + Math.max(0.0, max.z - prevVelocity.z));
        return velocityAlongLook(look, low, high, null);
    }

    public Vec3d limitReallyWorldBoost(Vec3d vec, Vec3d prev) {
        if (vec == null) return null;
        double maxHorizontal = Math.max(1.9949999999999999, prev.horizontalLength());
        double horizontal = vec.horizontalLength();
        if (horizontal > maxHorizontal) {
            double scale = maxHorizontal / horizontal;
            vec = new Vec3d(vec.x * scale, vec.y, vec.z * scale);
        }
        double maxLength = Math.max(3.0, prev.length());
        double length = vec.length();
        if (length > maxLength) vec = vec.multiply(maxLength / length);
        return vec;
    }

    public Vec3d limitBravoBoost(Vec3d vec, Vec3d prev) {
        if (vec == null) return null;
        double maxHorizontal = Math.max(2.25, prev.horizontalLength());
        double horizontal = vec.horizontalLength();
        if (horizontal > maxHorizontal) {
            double scale = maxHorizontal / horizontal;
            vec = new Vec3d(vec.x * scale, vec.y, vec.z * scale);
        }
        double maxLength = Math.max(2.25, prev.length());
        double length = vec.length();
        if (length > maxLength) vec = vec.multiply(maxLength / length);
        return vec;
    }

    public Vec3d predictElytra(Vec3d vel, Vec3d look, float pitchDeg) {
        return predictElytra(vel, look, pitchDeg, vel.y,
                mc.player.getAttributeValue(net.minecraft.entity.attribute.EntityAttributes.GRAVITY),
                mc.player.hasStatusEffect(StatusEffects.SLOW_FALLING));
    }

    public Vec3d predictElytra(Vec3d vel, Vec3d look, float pitchDeg, double gravity, boolean slowFalling) {
        return predictElytra(vel, look, pitchDeg, vel.y, gravity, slowFalling);
    }

    public Vec3d predictElytra(Vec3d vel, Vec3d look, float pitchDeg, double velY, double gravity, boolean slowFalling) {
        float pitchRad = pitchDeg * 0.017453292F;
        double horizontalLook = Math.sqrt(look.x * look.x + look.z * look.z);
        double horizontalVel = vel.horizontalLength();
        double cos = Math.cos(pitchRad);
        cos = cos * cos * Math.min(1.0, look.length() / 0.4);
        double grav = gravity;
        if (grav <= 0.0 && slowFalling) {
            grav = Math.min(grav, 0.01);
        }
        Vec3d out = vel.add(0.0, grav * (-1.0 + cos * 0.75), 0.0);
        if (out.y < 0.0 && horizontalLook > 0.0) {
            double lift = out.y * -0.1 * cos;
            out = out.add(look.x * lift / horizontalLook, lift, look.z * lift / horizontalLook);
        }
        if (pitchRad < 0.0F && horizontalLook > 0.0) {
            double side = horizontalVel * -Math.sin(pitchRad) * 0.04;
            out = out.add(-look.x * side / horizontalLook, side * 3.2, -look.z * side / horizontalLook);
        }
        if (horizontalLook > 0.0) {
            out = out.add((look.x / horizontalLook * horizontalVel - out.x) * 0.1, 0.0,
                    (look.z / horizontalLook * horizontalVel - out.z) * 0.1);
        }
        return out.multiply(0.9900000095367432, 0.9800000190734863, 0.9900000095367432);
    }

    public double fireworkMin(double current, double previous, double margin) {
        double sum = (Math.min(-margin, current) + Math.min(-margin, previous)) * 1.7;
        return Math.max(-1.7, sum);
    }

    public double fireworkMax(double current, double previous, double margin) {
        double sum = (Math.max(margin, current) + Math.max(margin, previous)) * 1.7;
        return Math.min(1.7, sum);
    }

    public Vec3d velocityAlongLook(Vec3d look, Vec3d min, Vec3d max, Double targetSpeed) {
        double lo = 0.0;
        double hi = Double.POSITIVE_INFINITY;
        double[] current = {min.x, min.y, min.z};
        double[] boundMax = {max.x, max.y, max.z};
        double[] dir = {look.x, look.y, look.z};
        for (int axis = 0; axis < 3; axis++) {
            double a = current[axis] + 0.005;
            double b = boundMax[axis] - 0.005;
            double d = dir[axis];
            if (a > b) return null;
            if (Math.abs(d) < 1.0E-4) {
                if (a > 0.0 || b < 0.0) return null;
            } else {
                double t1 = a / d;
                double t2 = b / d;
                lo = Math.max(lo, Math.min(t1, t2));
                hi = Math.min(hi, Math.max(t1, t2));
            }
        }
        if (Double.isFinite(hi) && hi > 0.0 && hi >= lo) {
            double t = targetSpeed == null ? hi : MathHelper.clamp(targetSpeed, lo, hi);
            return look.multiply(t);
        }
        return null;
    }

    public Vec3d closestPoint(Box box, Vec3d point) {
        return new Vec3d(
                MathHelper.clamp(point.x, box.minX, box.maxX),
                MathHelper.clamp(point.y, box.minY, box.maxY),
                MathHelper.clamp(point.z, box.minZ, box.maxZ));
    }

    public double distanceToBoxSqr(Vec3d point, Box box) {
        return point.squaredDistanceTo(closestPoint(box, point));
    }

    public void resetBoost() {
        this.prevVelocity = null;
        this.hasPrev = false;
        this.prevYaw = 0.0F;
        this.prevPitch = 0.0F;
    }
}
