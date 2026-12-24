package realclient.module.impl.combat;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.List;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.Items;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import realclient.event.EventInit;
import realclient.event.impl.EventUpdate;
import realclient.event.render.WorldRenderEvent;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.impl.ListSetting;
import realclient.module.api.setting.impl.ModeSetting;
import realclient.module.api.setting.impl.SliderSetting;
import realclient.module.impl.combat.aura.AttackAura;

/**
 * Dimasik ElytraTarget port: перегон (overtake prediction) of the aura target while
 * both players glide. Modes: Обычный (aim-point along view vector scaled by
 * "Значение перегона") and Умный (tick simulation with collision). Compat API kept
 * for AttackAura/StrikeManager: predict/predictDonor/attackRange/getInstance.
 */
@IModule(name = "ElytraTarget", description = "Наведение и перегон цели на элитрах", category = Category.COMBAT, bind = -1)
@Environment(EnvType.CLIENT)
public class ElytraTarget extends Module {
    private static ElytraTarget instance;

    private final ModeSetting rotation = new ModeSetting("Ротация", "Быстрая", "Быстрая", "Текущая");
    private final ListSetting settings = new ListSetting("Настройки",
            "Перегон", "Проверять наводку перегона", "Бить после перегона", "Отображать хитбокс");
    private final ModeSetting modPeregona = new ModeSetting("Мод перегона", "Обычный", "Обычный", "Умный")
            .hidden(() -> !settings.isSelected("Перегон"));
    private final SliderSetting distance = new SliderSetting("Дистанция", 3.0, 1.0, 5.0, 0.1);
    private final SliderSetting distancePeredAttakoi = new SliderSetting("Дистанция перед аттакой", 30.0, 1.0, 60.0, 1.0);
    private final SliderSetting tikiPredikta = new SliderSetting("Тики предикта", 3.0, 1.0, 20.0, 1.0)
            .hidden(() -> !(settings.isSelected("Перегон") && modPeregona.is("Умный")));
    private final SliderSetting znacheniePeregona = new SliderSetting("Значение перегона", 3.7, 1.0, 6.0, 0.1)
            .hidden(() -> !(settings.isSelected("Перегон") && modPeregona.is("Обычный")));

    /** Compat: attack distance slider used by AttackAura.attackDistance(). */
    public final SliderSetting attackRange = distance;

    private Box box;
    private LivingEntity entity;
    private final Map<Integer, SpatialNode> trackerMap = new HashMap<>();

    /** PredictionTicksMustTracker.SpatialNode (verbatim fields, Yarn types). */
    private static class SpatialNode {
        private Vec3d vec;
        private Vec3d vec3 = Vec3d.ZERO;
        private float value;
        private float amount;
        private float factor;
        private float scale;
        private int count;
        private int index;
        private boolean enabled;
    }
    private int count = -1;
    private Vec3d vec;

    public ElytraTarget() {
        instance = this;
        settings.selected = new ArrayList<>(List.of("Перегон", "Проверять наводку перегона"));
        this.addSettings(rotation, settings, modPeregona, distance, distancePeredAttakoi, tikiPredikta, znacheniePeregona);
    }

    public static ElytraTarget getInstance() {
        return instance;
    }

    public Vec3d resolveVec(LivingEntity otherEntity) {
        if (otherEntity == null || mc.player == null) {
            return null;
        }
        if (this.entity == otherEntity && this.count == mc.player.age) {
            return this.vec;
        }
        this.entity = otherEntity;
        this.count = mc.player.age;
        this.vec = this.buildVec(otherEntity);
        return this.vec;
    }

    public boolean select() {
        return this.enable
            && mc.player != null
            && mc.player.isGliding()
            && mc.player.getEquippedStack(EquipmentSlot.CHEST).isOf(Items.ELYTRA);
    }

    public boolean isValidLiving(LivingEntity otherEntity) {
        return !this.isReady();
    }

    public boolean isEntityValid(LivingEntity otherEntity) {
        Vec3d otherVec = this.resolveVec(otherEntity);
        if (otherVec == null) {
            return false;
        }
        Box otherBox = new Box(
            otherVec.x - otherEntity.getWidth() / 2.0F,
            otherVec.y,
            otherVec.z - otherEntity.getWidth() / 2.0F,
            otherVec.x + otherEntity.getWidth() / 2.0F,
            otherVec.y + otherEntity.getHeight(),
            otherVec.z + otherEntity.getWidth() / 2.0F
        );
        boolean flag = !this.settings.isSelected("Перегон")
            || !this.settings.isSelected("Проверять наводку перегона")
            || isBoxValid(otherBox, this.distance.get().floatValue() * 2.0F);
        boolean active = !this.settings.isSelected("Перегон")
            || !this.settings.isSelected("Бить после перегона")
            || mc.player.squaredDistanceTo(otherVec) <= this.distance.get() * this.distance.get();
        return flag && active;
    }

    private Vec3d buildVec(LivingEntity otherEntity) {
        Vec3d smart = null;
        if (modPeregona.is("Умный")) {
            smart = smartPredict(otherEntity, tikiPredikta.get().intValue());
        }
        if (modPeregona.is("Обычный")) {
            Vec3d otherVec = buildVecSimple(otherEntity, znacheniePeregona.get().floatValue());
            if (this.settings.isSelected("Отображать хитбокс")) {
                this.box = this.resolveBounds(otherEntity, otherVec);
            }
            return otherVec;
        } else if (smart != null) {
            if (this.settings.isSelected("Отображать хитбокс")) {
                this.box = this.resolveBounds(otherEntity, smart);
            }
            return smart;
        } else {
            return null;
        }
    }

    /** PredictionTicksMustTracker.buildVec equivalent: aim point along the view vector. */
    private static Vec3d buildVecSimple(LivingEntity entity, float value) {
        return entity.getEntityPos()
            .add(0.0, entity.getHeight() / 2.0F + 0.5F, 0.0)
            .add(entity.getRotationVec(1.0F).multiply(value));
    }

    /** PredictionTicksMustTracker.interpolated target candidate (Yarn glide/velocity loop). */
    private Vec3d smartPredict(LivingEntity entity, int ticks) {
        if (mc.player == null || mc.world == null || entity == null) {
            return null;
        }
        boolean flag = entity == mc.player;
        SpatialNode spatialNode = trackerMap.get(entity.getId());
        Vec3d position = entity.getEntityPos();
        Vec3d vec = flag ? position : renderPos(entity);
        Box box = entity.getBoundingBox().offset(vec.subtract(position));
        Vec3d velocity;
        if (flag) {
            velocity = entity.getVelocity();
        } else if (spatialNode != null && spatialNode.vec3.lengthSquared() > 0.0) {
            velocity = spatialNode.vec3;
        } else {
            velocity = new Vec3d(entity.getX() - entity.lastX, entity.getY() - entity.lastY, entity.getZ() - entity.lastZ);
        }
        boolean active = spatialNode != null && spatialNode.enabled;
        float yaw = measureLiving(entity);
        float pitch = calculateLiving(entity);
        float yawDelta;
        float pitchDelta;
        if (spatialNode != null && !flag) {
            yawDelta = spatialNode.factor;
            pitchDelta = spatialNode.scale;
        } else {
            yawDelta = MathHelper.wrapDegrees(entity.getYaw() - entity.lastYaw);
            pitchDelta = entity.getPitch() - entity.lastPitch;
        }
        double gravity = entity.getAttributeValue(EntityAttributes.GRAVITY);
        boolean slowFalling = entity.hasStatusEffect(StatusEffects.SLOW_FALLING);
        boolean valid = true;
        boolean ready = false;
        double fall = entity.fallDistance;
        for (int i = 0; i < ticks; i++) {
            double g = slowFalling && velocity.y <= 0.0 ? Math.min(gravity, 0.01) : gravity;
            if (valid) {
                yaw += yawDelta;
                pitch = MathHelper.clamp(pitch + pitchDelta, -90.0F, 90.0F);
                yawDelta *= 0.8F;
                pitchDelta *= 0.8F;
                velocity = flightStep(velocity, yaw, pitch, g, active);
            } else {
                velocity = new Vec3d(velocity.x * 0.546, -g * 0.98, velocity.z * 0.546);
            }
            Vec3d moved = Entity.adjustMovementForCollisions(entity, velocity, box, mc.world, java.util.List.of());
            box = box.offset(moved);
            vec = vec.add(moved);
            boolean hitX = velocity.x != moved.x;
            boolean hitY = velocity.y != moved.y;
            boolean hitZ = velocity.z != moved.z;
            ready = hitY && velocity.y < 0.0;
            velocity = new Vec3d(hitX ? 0.0 : velocity.x, hitY ? 0.0 : velocity.y, hitZ ? 0.0 : velocity.z);
            if (ready) {
                fall = 0.0;
                valid = false;
            } else if (valid && velocity.y > -0.5) {
                fall = 1.0;
            } else if (moved.y < 0.0) {
                fall -= moved.y;
            }
        }
        return vec;
    }

    private void updateTracker(LivingEntity entity) {
        if (mc.player == null || mc.world == null || entity == null) {
            return;
        }
        trackerMap.keySet().removeIf(id -> mc.world.getEntityById(id) == null);
        SpatialNode node = trackerMap.computeIfAbsent(entity.getId(), id -> new SpatialNode());
        boolean own = entity == mc.player;
        Vec3d pos = own ? entity.getEntityPos() : renderPos(entity);
        float yaw = measureLiving(entity);
        float pitch = calculateLiving(entity);
        int tick = mc.player.age;
        if (node.vec == null) {
            node.vec = pos;
            node.value = yaw;
            node.amount = pitch;
            node.count = tick;
            node.index = tick;
        } else {
            if (yaw == node.value && pitch == node.amount) {
                if (tick - node.index > 3) {
                    node.factor = 0.0F;
                    node.scale = 0.0F;
                }
            } else {
                int dt = Math.max(1, tick - node.index);
                node.factor = MathHelper.wrapDegrees(yaw - node.value) / dt;
                node.scale = (pitch - node.amount) / dt;
                node.value = yaw;
                node.amount = pitch;
                node.index = tick;
            }
            if (pos.equals(node.vec)) {
                if (tick - node.count > 3) {
                    node.vec3 = Vec3d.ZERO;
                    node.enabled = false;
                }
            } else {
                int dt = Math.max(1, tick - node.count);
                Vec3d measured = pos.subtract(node.vec).multiply(1.0 / dt);
                if (entity.isGliding() && node.vec3.lengthSquared() > 1.0E-6) {
                    double gravity = entity.getAttributeValue(EntityAttributes.GRAVITY);
                    Vec3d next = node.vec3;
                    for (int i = 0; i < dt; i++) {
                        next = flightStep(next, yaw, pitch, gravity, false);
                    }
                    node.enabled = measured.length() - next.length() > 0.04;
                } else {
                    node.enabled = false;
                }
                node.vec3 = measured;
                node.vec = pos;
                node.count = tick;
            }
        }
    }

    private Vec3d renderPos(LivingEntity entity) {
        return new Vec3d(entity.lastRenderX, entity.lastRenderY, entity.lastRenderZ);
    }

    private float measureLiving(LivingEntity entity) {
        if (entity == mc.player) {
            return entity.getYaw();
        }
        return entity.getYaw();
    }

    private float calculateLiving(LivingEntity entity) {
        if (entity == mc.player) {
            return entity.getPitch();
        }
        return entity.getPitch();
    }

    /** Entity.collideBoundingBox equivalent: clamp velocity axes against the world. */
    private Vec3d moveWithCollisions(LivingEntity entity, Vec3d velocity, Box box) {
        double dx = clampAxis(entity, velocity.x, box, net.minecraft.util.math.Direction.Axis.X);
        box = box.offset(dx, 0.0, 0.0);
        double dy = clampAxis(entity, velocity.y, box, net.minecraft.util.math.Direction.Axis.Y);
        box = box.offset(0.0, dy, 0.0);
        double dz = clampAxis(entity, velocity.z, box, net.minecraft.util.math.Direction.Axis.Z);
        return new Vec3d(dx, dy, dz);
    }

    private double clampAxis(LivingEntity entity, double amount, Box box, net.minecraft.util.math.Direction.Axis axis) {
        Box moved = switch (axis) {
            case X -> box.offset(amount, 0.0, 0.0);
            case Y -> box.offset(0.0, amount, 0.0);
            case Z -> box.offset(0.0, 0.0, amount);
        };
        if (mc.world.isSpaceEmpty(entity, moved)) {
            return amount;
        }
        double lo = 0.0;
        double hi = amount;
        for (int i = 0; i < 12; i++) {
            double mid = (lo + hi) / 2.0;
            Box trial = switch (axis) {
                case X -> box.offset(mid, 0.0, 0.0);
                case Y -> box.offset(0.0, mid, 0.0);
                case Z -> box.offset(0.0, 0.0, mid);
            };
            if (mc.world.isSpaceEmpty(entity, trial)) {
                lo = mid;
            } else {
                hi = mid;
            }
        }
        return lo;
    }

    /** PredictionTicksMustTracker.findVec equivalent. */
    private static Vec3d flightStep(Vec3d velocity, float yaw, float pitch, double gravity) {
        return flightStep(velocity, yaw, pitch, gravity, false);
    }

    private static Vec3d flightStep(Vec3d velocity, float yaw, float pitch, double gravity, boolean active) {
        Vec3d look = Vec3d.fromPolar(pitch, yaw);
        if (active) {
            velocity = velocity.add(
                look.x * 0.1 + (look.x * 1.5 - velocity.x) * 0.5,
                look.y * 0.1 + (look.y * 1.5 - velocity.y) * 0.5,
                look.z * 0.1 + (look.z * 1.5 - velocity.z) * 0.5
            );
        }
        double offset = Math.sqrt(look.x * look.x + look.z * look.z);
        double horizontal = velocity.horizontalLength();
        double ratio = MathHelper.square(Math.cos(Math.toRadians(pitch)));
        Vec3d vec = velocity.add(0.0, gravity * (-1.0 + ratio * 0.75), 0.0);
        if (vec.y < 0.0 && offset > 0.0) {
            double dist = vec.y * -0.1 * ratio;
            vec = vec.add(look.x * dist / offset, dist, look.z * dist / offset);
        }
        double pitchRad = Math.toRadians(pitch);
        if (pitchRad < 0.0 && offset > 0.0) {
            double coord = horizontal * -Math.sin(pitchRad) * 0.04;
            vec = vec.add(-look.x * coord / offset, coord * 3.2, -look.z * coord / offset);
        }
        if (offset > 0.0) {
            vec = vec.add((look.x / offset * horizontal - vec.x) * 0.1, 0.0, (look.z / offset * horizontal - vec.z) * 0.1);
        }
        return vec.multiply(0.99, 0.98, 0.99);
    }

    public boolean isValid() {
        return this.enable
            && mc.player != null
            && this.rotation.is("Быстрая")
            && mc.player.isGliding()
            && mc.player.getEquippedStack(EquipmentSlot.CHEST).isOf(Items.ELYTRA);
    }

    public boolean selectLiving(LivingEntity otherEntity) {
        return this.enable
            && mc.player != null
            && otherEntity != null
            && this.settings.isSelected("Перегон")
            && mc.player.isGliding()
            && mc.player.getEquippedStack(EquipmentSlot.CHEST).isOf(Items.ELYTRA)
            && otherEntity.isGliding()
            && otherEntity.getEquippedStack(EquipmentSlot.CHEST).isOf(Items.ELYTRA);
    }

    @EventInit
    public void onPlayerTickEvent(EventUpdate event) {
        AttackAura aura = AttackAura.getInstance();
        if (aura == null || aura.getTarget() == null) {
            this.box = null;
        } else if (mc.world != null && mc.player != null) {
            updateTracker(aura.getTarget());
        }
    }

    public SliderSetting getSliderSetting() {
        return this.distance;
    }

    public SliderSetting getSliderSettingValue() {
        return this.distancePeredAttakoi;
    }

    public ListSetting getMultiSettings() {
        return this.settings;
    }

    @Override
    public void onDisable() {
        this.entity = null;
        this.count = -1;
        this.vec = null;
        this.box = null;
        this.trackerMap.clear();
        super.onDisable();
    }

    public boolean isReady() {
        return false;
    }

    public Vec3d findVec(boolean flag) {
        if (this.enable && mc.player != null) {
            AttackAura attackAuraModule = AttackAura.getInstance();
            LivingEntity otherEntity = attackAuraModule == null ? null : attackAuraModule.getTarget();
            if (attackAuraModule != null && attackAuraModule.enable && otherEntity != null && otherEntity.isAlive()) {
                if (flag && this.selectLiving(otherEntity)) {
                    Vec3d otherVec = this.resolveVec(otherEntity);
                    if (otherVec != null) {
                        return otherVec.add(0.0, otherEntity.getHeight() / 2.0, 0.0);
                    }
                }
                return otherEntity.getBoundingBox().getCenter();
            } else {
                return null;
            }
        } else {
            return null;
        }
    }

    @EventInit
    public void onRender3DEvent(WorldRenderEvent event) {
        // Source draws with XrayRenderPipeline lines (white); Yarn route through ZWorldRender.
        if (this.box != null && this.settings.isSelected("Отображать хитбокс")) {
            realclient.zenith.ZWorldRender.queue(this.box, 0xFFFFFFFF);
        }
    }

    /** ElytraTargetState.isBoxValid equivalent (block-clipped ray vs box). */
    private boolean isBoxValid(Box box, float value) {
        Vec3d eye = mc.player.getEyePos();
        Vec3d direction = mc.player.getRotationVec(1.0F);
        Vec3d end = eye.add(direction.multiply(value));
        var hit = mc.world.raycast(new net.minecraft.world.RaycastContext(eye, end,
                net.minecraft.world.RaycastContext.ShapeType.COLLIDER,
                net.minecraft.world.RaycastContext.FluidHandling.NONE, mc.player));
        double reach = value;
        if (hit.getType() != net.minecraft.util.hit.HitResult.Type.MISS) {
            reach = Math.sqrt(eye.squaredDistanceTo(hit.getPos()));
            end = eye.add(direction.multiply(reach));
        }
        return box.contains(eye) || box.raycast(eye, end).isPresent();
    }

    private Box resolveBounds(LivingEntity otherEntity, Vec3d otherVec) {
        return new Box(
            otherVec.add(-otherEntity.getWidth() / 2.0F, 0.0, -otherEntity.getWidth() / 2.0F),
            otherVec.add(otherEntity.getWidth() / 2.0F, otherEntity.getHeight(), otherEntity.getWidth() / 2.0F)
        );
    }

    /** Compat for AttackAura: predicted aim point (Smart mode ticks / fallback base). */
    public Vec3d predict(LivingEntity entity, Vec3d base) {
        Vec3d resolved = resolveVec(entity);
        return resolved != null ? resolved : base;
    }

    /** Compat hook for ElytraTargetFireworkMixin: dimasik has no firework response state. */
    public void onFirework(LivingEntity shooter) {
    }

    /** Compat hook for ElytraTargetGlideMixin: dimasik slowdown is handled by glide physics itself. */
    public Vec3d onGlidingVelocity(Vec3d velocity) {
        return velocity;
    }

    /** Compat alias used by older aura code paths. */
    public Vec3d predictDonor(LivingEntity entity) {
        return resolveVec(entity);
    }
}
