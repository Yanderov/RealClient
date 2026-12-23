package realclient.utils.silentrot.elytra;

import java.util.List;
import realclient.utils.silentrot.MinecraftAccess;
import realclient.event.render.EventRender3D;
import realclient.module.impl.combat.ElytraTarget;
import realclient.utils.silentrot.SilentRotation;
import realclient.utils.silentrot.setting.BooleanSetting;
import realclient.utils.silentrot.setting.ModeSetting;
import realclient.utils.silentrot.setting.NumberSetting;
import realclient.utils.silentrot.setting.SilentSetting;
import realclient.module.api.setting.Setting;
import net.minecraft.client.network.ClientPlayerEntity;
import realclient.utils.silentrot.access.PositionInterpolatorTargets;
import net.minecraft.util.math.MathHelper;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.PositionInterpolator;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Items;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

public final class PredictiveElytraTargeting implements MinecraftAccess {

    public final NumberSetting attackDistance;

    private final ElytraTarget owner;

    public final NumberSetting predictTicks;

    private static final float NORMAL_OVERTAKE = 3.7F;

    private Box hitbox;

    public final BooleanSetting checkAim;

    public final BooleanSetting showHitbox;

    public final ModeSetting overtakeMode;

    public final BooleanSetting overtake;

    public final BooleanSetting hitAfterOvertake;

    public final ModeSetting rotation;

    public final NumberSetting distance;

    public double range() {
        return this.distance.getValue() + this.attackDistance.getValue();
    }

    public boolean overtaking(LivingEntity entity) {
        return this.active() && 
            this.overtake.getValue() && 
            entity != null && 
            entity.isAlive() && 
            entity.getEntityWorld() == mc.world && 
            entity.isGliding() && 
            entity.getEquippedStack(EquipmentSlot.CHEST)
            .isOf(Items.ELYTRA);
    }

    public boolean active() {
        return this.owner.isEnabled() && 
            this.owner.isReallyWorld() && 
            mc.player != null && 
            mc.world != null && 
            mc.player.isGliding() && 
            mc.player.getEquippedStack(EquipmentSlot.CHEST)
            .isOf(Items.ELYTRA);
    }

    public boolean canHit(LivingEntity entity) {
        Vec3d vector = this.aimPoint(entity);
        if (vector == null) {
            return false;
        } else {
            Box bounds = boxAt(entity, vector);
            double var4 = this.distance.getValue();
            boolean var6 = !this.overtake.getValue() || !this.checkAim.getValue() || lookHits(bounds, var4 * 2.0);
            boolean var7 = !this.overtake.getValue() || !this.hitAfterOvertake.getValue() || mc.player.squaredDistanceTo(vector) <= var4 * var4;
            return var6 && var7;
        }
    }

    private static Vec3d normalPoint(LivingEntity entity, float var1) {
        return entity.getEntityPos()
            .add(0.0, entity.getHeight() / 2.0F + 0.5F, 0.0)
            .add(Vec3d.fromPolar(viewPitch(entity), viewYaw(entity))
            .multiply(var1));
    }

    private static Vec3d predictPosition(LivingEntity entity, int var1) {
        boolean var2 = entity == mc.player;
        Vec3d vector = var2 ? entity.getEntityPos() : serverPosition(entity);
        Box bounds = entity.getBoundingBox().offset(vector.subtract(entity.getEntityPos()));
        Vec3d vector2 = var2 ? entity.getVelocity() : new Vec3d(entity.getX() - entity.lastX, entity.getY() - entity.lastY, entity.getZ() - entity.lastZ);
        float var6 = interpolationYaw(entity);
        float var7 = interpolationPitch(entity);
        float var8 = MathHelper.wrapDegrees(entity.getYaw() - entity.lastYaw);
        float var9 = entity.getPitch() - entity.lastPitch;
        double attributeValue = entity.getAttributeValue(EntityAttributes.GRAVITY);
        boolean hasEffect = entity.hasStatusEffect(StatusEffects.SLOW_FALLING);
        boolean var13 = true;
        for (int index = 0; index < var1; index++) {
            double var15 = hasEffect && vector2.y <= 0.0 ? Math.min(attributeValue, 0.01) : attributeValue;
            if (var13) {
                var6 += var8;
                var7 = MathHelper.clamp(var7 + var9, -90.0F, 90.0F);
                var8 *= 0.8F;
                var9 *= 0.8F;
                vector2 = glide(vector2, var6, var7, var15);
            } else {
                vector2 = new Vec3d(vector2.x * 0.546, -var15 * 0.98, vector2.z * 0.546);
            }
            Vec3d vector3 = Entity.adjustMovementForCollisions(entity, vector2, bounds, entity.getEntityWorld(), List.of());
            bounds = bounds.offset(vector3);
            vector = vector.add(vector3);
            boolean var18 = vector2.x != vector3.x;
            boolean var19 = vector2.y != vector3.y;
            boolean var20 = vector2.z != vector3.z;
            boolean var21 = var19 && vector2.y < 0.0;
            vector2 = new Vec3d(var18 ? 0.0 : vector2.x, var19 ? 0.0 : vector2.y, var20 ? 0.0 : vector2.z);
            if (var21) {
                var13 = false;
            }
        }
        return vector;
    }

    private static float interpolationPitch(LivingEntity entity) {
        if (entity == mc.player) {
            return entity.getPitch();
        } else {
            PositionInterpolatorTargets target = interpolationTarget(entity);
            return target != null ? target.silentrot$targetPitch(entity.getPitch()) : entity.getPitch();
        }
    }

    public PredictiveElytraTargeting(ElytraTarget owner) {
        this.owner = owner;
        this.rotation = this.add(new ModeSetting("Ротация", "Быстрая", "Быстрая", "Текущая"));
        this.overtake = this.add(new BooleanSetting("Перегон", true));
        this.checkAim = this.add(new BooleanSetting("Проверять наводку перегона", true));
        this.hitAfterOvertake = this.add(new BooleanSetting("Бить после перегона", false));
        this.showHitbox = this.add(new BooleanSetting("Отображать хитбокс", false));
        this.overtakeMode = this.add(new ModeSetting("Мод перегона", "Обычный", "Обычный", "Умный"));
        this.distance = this.add(new NumberSetting("Дистанция", 3.0, 1.0, 5.0, 0.1));
        this.attackDistance = this.add(new NumberSetting("Дистанция перед аттакой", 30.0, 1.0, 60.0, 1.0));
        this.predictTicks = this.add(new NumberSetting("Тики предикта", 3.0, 1.0, 20.0, 1.0));
        this.checkAim.visibleWhen(() -> owner.isReallyWorld() && this.overtake.getValue());
        this.hitAfterOvertake.visibleWhen(() -> owner.isReallyWorld() && this.overtake.getValue());
        this.overtakeMode.visibleWhen(() -> owner.isReallyWorld() && this.overtake.getValue());
        this.predictTicks.visibleWhen(() -> owner.isReallyWorld() && this.overtake.getValue() && this.overtakeMode.is("Умный"));
    }

    private static float viewYaw(LivingEntity entity) {
        if (entity == mc.player) {
            return entity.getYaw();
        } else {
            return entity instanceof PlayerEntity ? ElytraPrediction.yaw(entity) : entity.getYaw();
        }
    }

    public boolean rotate(LivingEntity entity, ClientPlayerEntity player) {
        Vec3d vector = this.aimPoint(entity);
        if (vector == null) {
            return false;
        } else {
            Vec3d vector2 = vector.add(0.0, entity.getHeight() / 2.0F, 0.0);
            Vec3d vector3 = vector2.subtract(player.getEyePos());
            float var6 = (float) Math.toDegrees(Math.atan2(vector3.z, vector3.x)) - 90.0F;
            float var7 = (float) (-Math.toDegrees(Math.atan2(vector3.y, Math.hypot(vector3.x, vector3.z))));
            float var8 = SilentRotation.isActive() ? SilentRotation.getServerYaw() : player.getYaw();
            float var9 = SilentRotation.isActive() ? SilentRotation.getServerPitch() : player.getPitch();
            float var10 = MathHelper.wrapDegrees(var6 - var8);
            float var11 = var7 - var9;
            if (this.rotation.is("Текущая")) {
                var10 = MathHelper.clamp(var10, -45.0F, 45.0F);
                var11 = MathHelper.clamp(var11, -22.0F, 22.0F);
            }
            SilentRotation.setRotation(var8 + var10, MathHelper.clamp(var9 + var11, -90.0F, 90.0F));
            return true;
        }
    }

    public void render(EventRender3D event) {
        Box bounds = this.hitbox;
        if (bounds != null && this.showHitbox.getValue() && this.active()) {
            ElytraPursuit.renderBox(event, bounds, -1);
        }
    }

    private static Vec3d serverPosition(LivingEntity entity) {
        PositionInterpolatorTargets target = interpolationTarget(entity);
        return target != null ? target.silentrot$targetPos() : entity.getEntityPos();
    }

    public void reset() {
        this.hitbox = null;
    }

    public Vec3d aimPoint(LivingEntity entity) {
        if (entity == null) {
            return null;
        } else {
            Vec3d vector = this.overtakeMode.is("Обычный") ? normalPoint(entity, 3.7F) : predictPosition(entity, (int) this.predictTicks.getValue()
                .doubleValue());
            if (vector != null && this.showHitbox.getValue()) {
                this.hitbox = boxAt(entity, vector);
            }
            return vector;
        }
    }

    private static Box boxAt(LivingEntity entity, Vec3d vector) {
        double var2 = entity.getWidth() / 2.0F;
        return new Box(vector.x - var2, vector.y, vector.z - var2, vector.x + var2, vector.y + entity.getHeight(), vector.z + var2);
    }

    private <S extends Setting<?>> S add(S setting) {
        ((SilentSetting) setting).visibleWhen(this.owner::isReallyWorld);
        return this.owner.addTestRw((S) setting);
    }

    private static Vec3d glide(Vec3d vector, float var1, float var2, double var3) {
        Vec3d vector2 = Vec3d.fromPolar(var2, var1);
        float var6 = var2 * (float) (Math.PI / 180.0);
        double var7 = Math.sqrt(vector2.x * vector2.x + vector2.z * vector2.z);
        double var9 = vector.horizontalLength();
        double var11 = MathHelper.square(Math.cos(var6));
        Vec3d vector3 = vector.add(0.0, var3 * (-1.0 + var11 * 0.75), 0.0);
        if (vector3.y < 0.0 && var7 > 0.0) {
            double var13 = vector3.y * -0.1 * var11;
            vector3 = vector3.add(vector2.x * var13 / var7, var13, vector2.z * var13 / var7);
        }
        if (var6 < 0.0F && var7 > 0.0) {
            double var16 = var9 * -MathHelper.sin(var6) * 0.04;
            vector3 = vector3.add(-vector2.x * var16 / var7, var16 * 3.2, -vector2.z * var16 / var7);
        }
        if (var7 > 0.0) {
            vector3 = vector3.add((vector2.x / var7 * var9 - vector3.x) * 0.1, 0.0, (vector2.z / var7 * var9 - vector3.z) * 0.1);
        }
        return vector3.multiply(0.99F, 0.98F, 0.99F);
    }

    private static boolean lookHits(Box bounds, double var1) {
        ClientPlayerEntity player = mc.player;
        float gameTimeDeltaPartialTick = mc.getRenderTickCounter().getTickProgress(true);
        Vec3d eyePosition = player.getCameraPosVec(gameTimeDeltaPartialTick);
        float var6 = SilentRotation.isActive() ? SilentRotation.getServerYaw() : player.getYaw();
        float var7 = SilentRotation.isActive() ? SilentRotation.getServerPitch() : player.getPitch();
        float var8 = var7 * (float) (Math.PI / 180.0);
        float var9 = -var6 * (float) (Math.PI / 180.0);
        float var10 = MathHelper.cos(var9);
        float var11 = MathHelper.sin(var9);
        float var12 = MathHelper.cos(var8);
        float var13 = MathHelper.sin(var8);
        Vec3d vector = new Vec3d(var11 * var12, -var13, var10 * var12);
        double var15 = var1 * var1;
        Vec3d vector2 = eyePosition.add(vector.multiply(var1, var1, var1));
        if (bounds.contains(eyePosition)) {
            return var15 >= 0.0;
        } else {
            var optional = bounds.raycast(eyePosition, vector2);
            if (optional.isEmpty()) {
                return false;
            } else {
                double var19 = eyePosition.squaredDistanceTo((Vec3d) optional.get());
                return var19 < var15 || var15 == 0.0;
            }
        }
    }

    public boolean unlimitedAttackRange() {
        return this.overtake.getValue() && this.hitAfterOvertake.getValue();
    }

    private static PositionInterpolatorTargets interpolationTarget(LivingEntity entity) {
        net.minecraft.entity.PositionInterpolator interpolation = entity.getInterpolator();
        return interpolation instanceof PositionInterpolatorTargets targets && targets.silentrot$targetPos() != null ? targets : null;
    }

    private static float interpolationYaw(LivingEntity entity) {
        if (entity == mc.player) {
            return entity.getYaw();
        } else {
            PositionInterpolatorTargets target = interpolationTarget(entity);
            return target != null ? target.silentrot$targetYaw(entity.getYaw()) : entity.getYaw();
        }
    }

    private static float viewPitch(LivingEntity entity) {
        if (entity == mc.player) {
            return entity.getPitch();
        } else {
            return entity instanceof PlayerEntity ? ElytraPrediction.pitch(entity) : entity.getPitch();
        }
    }
}
