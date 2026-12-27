package realclient.module.impl.movement;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.UnaryOperator;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.projectile.FireworkRocketEntity;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.network.packet.s2c.play.EntityVelocityUpdateS2CPacket;
import net.minecraft.network.packet.s2c.play.GameMessageS2CPacket;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import net.minecraft.network.packet.s2c.play.PlayerPositionLookS2CPacket;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import realclient.event.EventInit;
import realclient.event.impl.EventPacket;
import realclient.event.impl.EventPacketPostSend;
import realclient.event.impl.EventUpdate;
import realclient.event.player.EventOnTravelPost;
import realclient.event.player.EventPostMotion;
import realclient.event.render.RenderEvent;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.module.api.setting.impl.ModeSetting;
import realclient.module.api.setting.impl.SliderSetting;
import realclient.module.api.setting.impl.StringSetting;
import realclient.module.impl.combat.AutoMaceTarget;
import realclient.module.impl.combat.aura.AttackAura;
import realclient.renderengine.render.Renderer2D;
import realclient.utils.render.text.FontObject;

/**
 * Dimasik ElytraBooster port: replaces the vanilla firework glide velocity with a
 * computed entry (ElytraBoosterEntry verbatim math) for ReallyWorld modes, plus
 * BravoHvH/Custom yaw/pitch boost tables; GroundedGrim packet-velocity tracking.
 * Hooked via EventOnTravelPost on calcGlidingVelocity (local player only).
 */
@IModule(name = "ElytraBooster", description = "Boosts firework acceleration while flying on elytra", category = Category.MOVEMENT, bind = -1)
@Environment(EnvType.CLIENT)
public class ElytraBooster extends Module {

    /** ElytraBoosterEntry port (verbatim math). */
    static final class Entry {
        static final double AMOUNT = 1.0E-4;
        static final double AMOUNT_VALUE = 0.003;

        static Vec3d resolveVec(Vec3d vec, Vec3d otherVec) {
            return vec.multiply(0.5).add(otherVec.multiply(0.85));
        }

        static Vec3d createVec(Vec3d vec, Vec3d otherVec, float value, double delta, double alpha, boolean flag, boolean active, boolean enabled) {
            float scale = value * (float) (Math.PI / 180.0);
            double offset = otherVec.horizontalLength();
            double factor = vec.horizontalLength();
            double ratio = active ? MathHelper.cos(scale) : Math.cos(scale);
            ratio = ratio * ratio * Math.min(1.0, otherVec.length() / 0.4);
            if (active) {
                ratio = (float) ratio;
            }
            if (delta <= 0.0 && flag) {
                alpha = enabled ? 0.01 : Math.min(alpha, 0.01);
            }
            Vec3d nextVec = vec.add(0.0, alpha * (-1.0 + ratio * 0.75), 0.0);
            if (nextVec.y < 0.0 && offset > 0.0) {
                double dist = nextVec.y * -0.1 * ratio;
                nextVec = nextVec.add(otherVec.x * dist / offset, dist, otherVec.z * dist / offset);
            }
            if (scale < 0.0F && offset > 0.0) {
                double coord = factor * -MathHelper.sin(scale) * 0.04;
                nextVec = nextVec.add(-otherVec.x * coord / offset, coord * 3.2, -otherVec.z * coord / offset);
            }
            if (offset > 0.0) {
                nextVec = nextVec.add((otherVec.x / offset * factor - nextVec.x) * 0.1, 0.0, (otherVec.z / offset * factor - nextVec.z) * 0.1);
            }
            return nextVec.multiply(0.99, 0.98, 0.99);
        }

        static Vec3d loadVec(Vec3d vec, Vec3d otherVec, float value, double delta, double alpha, boolean flag, boolean active) {
            return createVec(vec, otherVec, value, delta, alpha, flag, active, active);
        }

        static Vec3d findVec(Vec3d vec, boolean flag) {
            boolean active = vec.horizontalLengthSquared() < 9.0E-6;
            return new Vec3d(
                flag ? (active ? 0.0 : vec.x) : (Math.abs(vec.x) < 0.003 ? 0.0 : vec.x),
                Math.abs(vec.y) < 0.003 ? 0.0 : vec.y,
                flag ? (active ? 0.0 : vec.z) : (Math.abs(vec.z) < 0.003 ? 0.0 : vec.z)
            );
        }

        record VelocityEntry(Vec3d velocity, Vec3d movement, Vec3d centre, Vec3d min, Vec3d max, boolean aligned) {
        }

        record StartAngles(Vec3d start, Vec3d look, Vec3d lastLook, float pitch, double gravity,
                           boolean slowFalling, int rockets, double residualCap, double horizontalExtra,
                           double verticalExtra, double movementThreshold, boolean legacyTrig,
                           boolean legacySlowGravity, boolean modernClamp, boolean hardEntity) {
        }

        static VelocityEntry computeVelocityEntry(StartAngles startAngles, Double value, UnaryOperator<Vec3d> unaryOperator) {
            if (isVecValid(startAngles.start())
                && isVecValid(startAngles.look())
                && isVecValid(startAngles.lastLook())
                && !(startAngles.look().lengthSquared() < 1.0E-12)
                && startAngles.rockets() > 0
                && Double.isFinite(startAngles.gravity())
                && Double.isFinite(startAngles.residualCap())) {
                Vec3d vec = startAngles.look().normalize();
                Vec3d otherVec = new Vec3d(
                    Math.max(0.0, calculate(startAngles.look().x, startAngles.lastLook().x, startAngles.rockets(), startAngles.residualCap()) + startAngles.horizontalExtra() - 1.0E-4),
                    Math.max(0.0, calculate(startAngles.look().y, startAngles.lastLook().y, startAngles.rockets(), startAngles.residualCap()) + startAngles.verticalExtra() - 1.0E-4),
                    Math.max(0.0, calculate(startAngles.look().z, startAngles.lastLook().z, startAngles.rockets(), startAngles.residualCap()) + startAngles.horizontalExtra() - 1.0E-4)
                );
                VelocityEntry velocityEntry = null;
                boolean flag = startAngles.start().lengthSquared() < startAngles.movementThreshold() * startAngles.movementThreshold();
                for (int i = 0; i < (flag ? 3 : 1); i++) {
                    Vec3d nextVec = i == 0 ? findVec(startAngles.start(), startAngles.modernClamp()) : (i == 1 ? Vec3d.ZERO : new Vec3d(0.0, startAngles.start().y, 0.0));
                    Vec3d prevVec = i == 0
                        ? otherVec
                        : otherVec.add(
                            0.99 * startAngles.movementThreshold() * 2.0 + startAngles.movementThreshold(),
                            startAngles.movementThreshold() * 2.0,
                            0.99 * startAngles.movementThreshold() * 2.0 + startAngles.movementThreshold());
                    for (int j = 0; j < 2; j++) {
                        Vec3d curVec = nextVec;
                        Vec3d tmpVec = j == 0 ? startAngles.look() : startAngles.lastLook();
                        for (int k = 0; k <= startAngles.rockets(); k++) {
                            if (k > 0) {
                                curVec = resolveVec(curVec, tmpVec);
                            }
                            Vec3d altVec = createVec(
                                curVec, startAngles.look(), startAngles.pitch(), startAngles.start().y, startAngles.gravity(), startAngles.slowFalling(), startAngles.legacyTrig(), startAngles.legacySlowGravity());
                            Vec3d subVec = altVec.subtract(prevVec);
                            Vec3d srcVec = altVec.add(prevVec);
                            if (startAngles.hardEntity()) {
                                subVec = new Vec3d(Math.min(subVec.x, 0.0) - 0.05, Math.min(subVec.y, 0.0), Math.min(subVec.z, 0.0) - 0.05);
                                srcVec = new Vec3d(Math.max(srcVec.x, 0.0) + 0.05, Math.max(srcVec.y, 0.0), Math.max(srcVec.z, 0.0) + 0.05);
                            }
                            Vec3d dstVec;
                            Vec3d minVec;
                            Vec3d maxVec;
                            if (isVecValid(
                                maxVec = unaryOperator.apply(
                                    minVec = (
                                                dstVec = value == null && vec.horizontalLengthSquared() > 0.01
                                                    ? interpolateVec(vec, subVec, srcVec)
                                                    : formatVec(vec, subVec, srcVec, value)
                                            ) != null ? dstVec : interpolate(vec, subVec, srcVec, value)))) {
                                Vec3d oldVec = buildVec(maxVec, vec);
                                Vec3d newVec = buildVec(vec, vec);
                                boolean active = oldVec.lengthSquared() > 1.0E-12 && oldVec.dotProduct(newVec) > 0.0 && oldVec.crossProduct(newVec).lengthSquared() <= 1.0E-12;
                                VelocityEntry otherVelocityEntry = new VelocityEntry(minVec, maxVec, altVec, subVec, srcVec, active);
                                if (isVelocityEntryValid(otherVelocityEntry, velocityEntry, vec, value)) {
                                    velocityEntry = otherVelocityEntry;
                                }
                                if (k > 0 && curVec.squaredDistanceTo(resolveVec(curVec, tmpVec)) < 1.0E-24) {
                                    break;
                                }
                            }
                        }
                        if (startAngles.look().squaredDistanceTo(startAngles.lastLook()) < 1.0E-24) {
                            break;
                        }
                    }
                }
                return velocityEntry;
            } else {
                return null;
            }
        }

        static Vec3d parseVec(Vec3d vec, Vec3d otherVec, Vec3d nextVec) {
            return new Vec3d(MathHelper.clamp(vec.x, otherVec.x, nextVec.x), MathHelper.clamp(vec.y, otherVec.y, nextVec.y), MathHelper.clamp(vec.z, otherVec.z, nextVec.z));
        }

        static Vec3d interpolateVec(Vec3d vec, Vec3d otherVec, Vec3d nextVec) {
            double value = vec.horizontalLength();
            Vec3d prevVec = new Vec3d(vec.x / value, 0.0, vec.z / value);
            Vec3d curVec = formatVec(prevVec, new Vec3d(otherVec.x, Double.NEGATIVE_INFINITY, otherVec.z), new Vec3d(nextVec.x, Double.POSITIVE_INFINITY, nextVec.z), null);
            if (curVec == null) {
                return null;
            }
            double delta = curVec.horizontalLength() * vec.y / value;
            return new Vec3d(curVec.x, MathHelper.clamp(delta, otherVec.y, nextVec.y), curVec.z);
        }

        static Vec3d buildVec(Vec3d vec, Vec3d otherVec) {
            return otherVec.horizontalLengthSquared() > 0.01 ? new Vec3d(vec.x, 0.0, vec.z) : vec;
        }

        static boolean isVelocityEntryValid(VelocityEntry velocityEntry, VelocityEntry otherVelocityEntry, Vec3d vec, Double value) {
            if (otherVelocityEntry == null) {
                return true;
            }
            if (value != null) {
                return velocityEntry.movement().squaredDistanceTo(vec.multiply(value)) < otherVelocityEntry.movement().squaredDistanceTo(vec.multiply(value));
            }
            if (velocityEntry.aligned() != otherVelocityEntry.aligned()) {
                return velocityEntry.aligned();
            }
            Vec3d otherVec = buildVec(velocityEntry.movement(), vec);
            Vec3d nextVec = buildVec(otherVelocityEntry.movement(), vec);
            Vec3d prevVec = buildVec(vec, vec).normalize();
            double delta = otherVec.length();
            double alpha = nextVec.length();
            double scale = delta > 1.0E-10 ? otherVec.dotProduct(prevVec) / delta : -2.0;
            double offset = alpha > 1.0E-10 ? nextVec.dotProduct(prevVec) / alpha : -2.0;
            return Math.abs(scale - offset) > 1.0E-8 ? scale > offset : otherVec.dotProduct(prevVec) > nextVec.dotProduct(prevVec);
        }

        static double calculate(double value, double delta, int count, double alpha) {
            return Math.min(alpha, Math.max(0.003, 0.5 * Math.abs(value - delta) * 0.85 * Math.min(count, 4)));
        }

        static Vec3d formatVec(Vec3d vec, Vec3d otherVec, Vec3d nextVec, Double value) {
            double delta = 0.0;
            double alpha = Double.POSITIVE_INFINITY;
            for (int i = 0; i < 3; i++) {
                double scale = i == 0 ? vec.x : (i == 1 ? vec.y : vec.z);
                double offset = i == 0 ? otherVec.x : (i == 1 ? otherVec.y : otherVec.z);
                double factor = i == 0 ? nextVec.x : (i == 1 ? nextVec.y : nextVec.z);
                if (Math.abs(scale) < 1.0E-10) {
                    if (offset > 0.0 || factor < 0.0) {
                        return null;
                    }
                } else {
                    delta = Math.max(delta, Math.min(offset / scale, factor / scale));
                    alpha = Math.min(alpha, Math.max(offset / scale, factor / scale));
                }
            }
            return Double.isFinite(alpha) && !(alpha <= 0.0) && !(alpha < delta) ? vec.multiply(value == null ? alpha : MathHelper.clamp(value, delta, alpha)) : null;
        }

        static Vec3d interpolate(Vec3d vec, Vec3d otherVec, Vec3d nextVec, Double value) {
            if (value != null) {
                return parseVec(vec.multiply(value), otherVec, nextVec);
            }
            if (!(vec.horizontalLengthSquared() > 0.01)) {
                double delta = 0.0;
                double alpha = Math.sqrt(
                        Math.max(otherVec.x * otherVec.x, nextVec.x * nextVec.x) + Math.max(otherVec.y * otherVec.y, nextVec.y * nextVec.y) + Math.max(otherVec.z * otherVec.z, nextVec.z * nextVec.z))
                    + 1.0;
                for (int i = 0; i < 48; i++) {
                    double scale = (delta + alpha) * 0.5;
                    double offset = vec.x * scale;
                    double factor = vec.y * scale;
                    double ratio = vec.z * scale;
                    double dist = (offset - MathHelper.clamp(offset, otherVec.x, nextVec.x)) * vec.x
                        + (factor - MathHelper.clamp(factor, otherVec.y, nextVec.y)) * vec.y
                        + (ratio - MathHelper.clamp(ratio, otherVec.z, nextVec.z)) * vec.z;
                    if (dist <= 1.0E-14) {
                        delta = scale;
                    } else {
                        alpha = scale;
                    }
                }
                return parseVec(vec.multiply(delta), otherVec, nextVec);
            } else {
                Vec3d prevVec = null;
                double coord = -2.0;
                double amount = Double.NEGATIVE_INFINITY;
                double weight = vec.horizontalLength();
                for (int j = 0; j < 4; j++) {
                    double x = (j & 1) == 0 ? otherVec.x : nextVec.x;
                    double y = (j & 2) == 0 ? otherVec.z : nextVec.z;
                    double z = Math.hypot(x, y);
                    double otherValue = (x * vec.x + y * vec.z) / weight;
                    double nextValue = z > 1.0E-10 ? otherValue / z : -2.0;
                    if (nextValue > coord + 1.0E-12 || Math.abs(nextValue - coord) <= 1.0E-12 && otherValue > amount) {
                        coord = nextValue;
                        amount = otherValue;
                        prevVec = new Vec3d(x, MathHelper.clamp(otherValue * vec.y / weight, otherVec.y, nextVec.y), y);
                    }
                }
                return prevVec;
            }
        }

        static boolean isVecValid(Vec3d vec) {
            return vec != null && Double.isFinite(vec.x) && Double.isFinite(vec.y) && Double.isFinite(vec.z);
        }
    }

    /** GroundedGrim velocity-entry state (ElytraBoosterState port). */
    static final class GrimState {
        private Object obj;
        private boolean enabled;
        private int count = Integer.MIN_VALUE;
        private int total = Integer.MIN_VALUE;
        private int limit = Integer.MIN_VALUE;
        private int ticks = Integer.MIN_VALUE;
        private int delay = Integer.MIN_VALUE;
        private int interval;
        private Vec3d vec;
        private float value;
        private float amount;
        private boolean active;

        void onFireworkBoost(Vec3d boostVec) {
            if (delay != mc.player.age) {
                vec = boostVec;
                delay = mc.player.age;
                interval = 1;
            } else {
                interval++;
            }
        }

        void handlePacket(Packet<?> packet) {
            if (packet instanceof net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket playerPacket) {
                value = playerPacket.getYaw(value);
                amount = playerPacket.getPitch(amount);
                active = true;
            }
        }

        void processPacket(Packet<?> packet) {
            if (mc.player != null
                && (packet instanceof PlayerPositionLookS2CPacket
                    || packet instanceof EntityVelocityUpdateS2CPacket motionPacket && motionPacket.getEntityId() == mc.player.getId())) {
                refresh();
            }
        }

        private boolean scan() {
            Box box = mc.player.getBoundingBox().contract(1.0E-5);
            for (BlockPos pos : BlockPos.iterateOutwards(BlockPos.ofFloored(box.minX, box.minY, box.minZ), MathHelper.floor(box.maxX - box.minX), MathHelper.floor(box.maxY - box.minY), MathHelper.floor(box.maxZ - box.minZ))) {
                var state = mc.world.getBlockState(pos);
                if (state.isOf(Blocks.COBWEB) || state.isOf(Blocks.SWEET_BERRY_BUSH) || state.isOf(Blocks.POWDER_SNOW)) {
                    return true;
                }
            }
            return false;
        }

        private static boolean isCountValid(int index, int size, int width) {
            return index != Integer.MIN_VALUE && size >= index && (long) size - index <= width;
        }

        Vec3d onElytraMove(Vec3d current) {
            if (mc.player != null && mc.world != null && mc.player.isGliding()) {
                AttackAura aura = AttackAura.getInstance();
                if (aura == null || !aura.enable || aura.getTarget() == null) {
                    int index = mc.player.age;
                    if (vec != null
                        && (long) index - delay == 1L
                        && interval > 0
                        && ticks != index
                        && !mc.player.isTouchingWater()
                        && !mc.player.isInLava()
                        && !mc.player.isOnGround()
                        && !mc.player.isClimbing()
                        && !mc.player.hasVehicle()
                        && !mc.player.isSpectator()
                        && !mc.player.getAbilities().flying
                        && !scan()) {
                        ticks = index;
                        float delta = mc.player.getYaw();
                        float alpha = mc.player.getPitch();
                        Vec3d otherVec = Vec3d.fromPolar(alpha, delta);
                        Vec3d nextVec = active ? Vec3d.fromPolar(amount, value) : otherVec;
                        double scale = 0.08;
                        boolean flag = mc.player.hasStatusEffect(StatusEffects.SLOW_FALLING);
                        Vec3d prevVec = mc.player.getVelocity();
                        Vec3d curVec = Entry.loadVec(prevVec, otherVec, alpha, prevVec.y, scale, flag, false);
                        if (!(curVec.squaredDistanceTo(current) > 1.0E-8)) {
                            Box box = mc.player.getBoundingBox();
                            for (Entity entity : mc.world.getOtherEntities(mc.player, box.expand(1.0))) {
                                if (entity instanceof net.minecraft.entity.vehicle.BoatEntity
                                        || entity instanceof net.minecraft.entity.mob.ShulkerEntity) {
                                    limit = index;
                                }
                                if (entity.canHit() && entity.getBoundingBox().intersects(box.expand(0.5))) {
                                    total = index;
                                }
                            }
                            double offset = isCountValid(total, index, 3) ? 0.05 : 0.0;
                            double factor = 0.0;
                            if (isCountValid(limit, index, 2)) {
                                offset += 0.03;
                                factor += 0.03;
                            }
                            if (isCountValid(count, index, 4)) {
                                double ratio = 1.0 - (index - count) / 5.0;
                                offset += 0.1 * ratio;
                                factor += 0.2 * ratio;
                            }
                            double dist = Math.max(prevVec.length(), vec.length()) + 3.0;
                            Box otherBox = box.expand(dist);
                            List<Entity> list = mc.world.getOtherEntities(mc.player, otherBox).stream().toList();
                            UnaryOperator<Vec3d> unaryOperator = mc.world.isSpaceEmpty(mc.player, otherBox)
                                ? UnaryOperator.identity()
                                : (UnaryOperator<Vec3d>) (tmpVec -> Entity.adjustMovementForCollisions(mc.player, tmpVec, box, mc.world, List.of()));
                            Entry.StartAngles startAngles = new Entry.StartAngles(
                                vec, otherVec, nextVec, alpha, scale, flag, interval, 0.02, offset, factor,
                                0.03, false, false, true, isCountValid(limit, index, 3));
                            Entry.VelocityEntry velocityEntry = Entry.computeVelocityEntry(startAngles, null, unaryOperator);
                            if (velocityEntry != null && Entry.isVecValid(velocityEntry.velocity())) {
                                return velocityEntry.velocity();
                            }
                        }
                    }
                }
            } else {
                refresh();
            }
            return current;
        }

        void refresh() {
            obj = null;
            enabled = false;
            count = total = limit = ticks = delay = Integer.MIN_VALUE;
            interval = 0;
            vec = null;
            active = false;
        }

        void update() {
            if (mc.player != null && mc.world != null) {
                if (obj != mc.world) {
                    refresh();
                    obj = mc.world;
                    enabled = mc.player.isGliding();
                }
                boolean flag = mc.player.isGliding();
                if (flag && !enabled) {
                    count = mc.player.age;
                }
                if (!flag) {
                    delay = Integer.MIN_VALUE;
                    interval = 0;
                    vec = null;
                    count = Integer.MIN_VALUE;
                }
                enabled = flag;
            } else {
                refresh();
            }
        }
    }

    public final ModeSetting mod = new ModeSetting(
        "Mode", "ReallyWorld", "ReallyWorld", "ReallyWorldNew", "GroundedGrim", "BravoHvH", "Custom");
    public final BooleanSetting risovatTekuschiyYaw = new BooleanSetting("Draw Current Yaw Or Pitch", false);
    public final BooleanSetting adaptatsiyaSkorosti = new BooleanSetting("Speed Adaptation", false);
    public final SliderSetting distanceDoTargets = new SliderSetting("Distance To Target", 3.0, 1.0, 5.0, 1.0)
            .hidden(() -> !adaptatsiyaSkorosti.get());
    private final BooleanSetting test = new BooleanSetting("Test", false)
            .hidden(() -> !mod.is("Custom"));
    public final BooleanSetting antitarget = new BooleanSetting("Anti-Target", false)
            .hidden(() -> !mod.is("ReallyWorld"));
    public final BooleanSetting naborThroughRazgon = new BooleanSetting("Build Up Speed", true)
            .hidden(() -> !mod.is("ReallyWorld"));
    public final SliderSetting razgonBlokTik = new SliderSetting("Acceleration (block/tick)", 1.8, 0.8, 4.0, 0.05)
            .hidden(() -> !(mod.is("ReallyWorld") && naborThroughRazgon.get()));
    private final SliderSetting[] sliderSettings = new SliderSetting[46];
    private final SliderSetting[] currentSliderSettings = new SliderSetting[46];
    public final StringSetting busterPoX = new StringSetting("Boost By X", "")
            .hidden(() -> !(mod.is("Custom") && !test.get()));
    public final SliderSetting poX = customSlider("0-5 По X");
    public final SliderSetting poXOption = customSlider("5-10 По X");
    public final SliderSetting poXSetting = customSlider("10-15 По X");
    public final SliderSetting currentSliderSetting = customSlider("15-20 По X");
    public final SliderSetting lastSliderSetting = customSlider("20-25 По X");
    public final SliderSetting nextSliderSetting = customSlider("25-30 По X");
    public final SliderSetting prevSliderSetting = customSlider("30-35 По X");
    public final SliderSetting activeSliderSetting = customSlider("35-40 По X");
    public final SliderSetting pendingSliderSetting = customSlider("40-45 По X");
    public final StringSetting busterPoY = new StringSetting("Boost By Y", "")
            .hidden(() -> !(mod.is("Custom") && !test.get()));
    public final SliderSetting poY = customSlider("0-5 По Y");
    public final SliderSetting poYOption = customSlider("5-10 По Y");
    public final SliderSetting poYSetting = customSlider("10-15 По Y");
    public final SliderSetting cachedSliderSetting = customSlider("15-20 По Y");
    public final SliderSetting defaultSliderSetting = customSlider("20-25 По Y");
    public final SliderSetting targetSliderSetting = customSlider("25-30 По Y");
    public final SliderSetting primarySliderSetting = customSlider("30-35 По Y");
    public final SliderSetting secondarySliderSetting = customSlider("35-40 По Y");
    public final SliderSetting fallbackSliderSetting = customSlider("40-45 По Y");

    private final GrimState grimState = new GrimState();
    private final GrimGlideState grimGlideState = new GrimGlideState();
    private final CacheEntry cacheEntry = new CacheEntry();
    private final CacheEntry cacheEntryValue = new CacheEntry();
    private static final Logger BOOST_LOGGER = LoggerFactory.getLogger("Dimasik/ElytraTrace");
    private final ArrayDeque<String> queue = new ArrayDeque<>();
    private Object obj;
    private long timestamp;
    private static ElytraBooster instance;

    private SliderSetting customSlider(String name) {
        return (SliderSetting) new SliderSetting(name, 1.5, 1.5, 2.5, 0.01)
            .hidden(() -> !(mod.is("Custom") && !test.get()));
    }

    public ElytraBooster() {
        instance = this;
        this.addSettings(mod, test, naborThroughRazgon, razgonBlokTik, antitarget, adaptatsiyaSkorosti, distanceDoTargets,
            busterPoX, poX, poXOption, poXSetting, currentSliderSetting, lastSliderSetting, nextSliderSetting,
            prevSliderSetting, activeSliderSetting, pendingSliderSetting,
            busterPoY, poY, poYOption, poYSetting, cachedSliderSetting, defaultSliderSetting, targetSliderSetting,
            primarySliderSetting, secondarySliderSetting, fallbackSliderSetting, risovatTekuschiyYaw);
        applySliderSettings(sliderSettings, "Yaw", "X/Z");
        applySliderSettings(currentSliderSettings, "Pitch", "Y");
    }

    public static ElytraBooster getInstance() {
        return instance;
    }

    private void applySliderSettings(SliderSetting[] otherSliderSettings, String text, String otherText) {
        this.addSettings(new StringSetting(text + " — boost" + otherText, "")
            .hidden(() -> !(mod.is("Custom") && test.get())));
        for (int i = 0; i < otherSliderSettings.length; i++) {
            otherSliderSettings[i] = (SliderSetting) new SliderSetting(text + " " + i + "° By " + otherText, 1.5, 1.5, 2.5, 0.01)
                .hidden(() -> !(mod.is("Custom") && test.get()));
            this.addSettings(otherSliderSettings[i]);
        }
    }

    private static Vec3d resolveVec(Vec3d vec, double value) {
        if (vec == null) {
            return null;
        } else {
            double delta = vec.length();
            if (Double.isFinite(delta) && Double.isFinite(value) && !(value < 0.0)) {
                return delta > value && delta > 0.0 ? vec.multiply(value / delta) : vec;
            } else {
                return vec;
            }
        }
    }

    private boolean shouldApply() {
        AutoMaceTarget target = realclient.RealClient.get == null || realclient.RealClient.get.manager == null
                ? null : realclient.RealClient.get.manager.get(AutoMaceTarget.class);
        return target != null && target.isHovered();
    }

    private boolean matches() {
        return mod.is("ReallyWorld") || mod.is("ReallyWorldNew");
    }

    private boolean isValidMode() {
        return mod.is("ReallyWorldNew") && mc.player != null && !mc.player.hasStatusEffect(StatusEffects.SLOW_FALLING);
    }

    private boolean isVisibleMode() {
        return mod.is("ReallyWorld") && grimState != null && false;
    }

    @Override
    public void onEnable() {
        grimGlideState.update();
        grimState.update();
        queue.clear();
        obj = null;
        timestamp = 0L;
        super.onEnable();
    }

    @Override
    public void onDisable() {
        grimGlideState.update();
        grimState.refresh();
        queue.clear();
        obj = null;
        super.onDisable();
    }

    @EventInit
    public void onTick(EventUpdate event) {
        if (!shouldApply() && !isVisibleMode()) {
            if (mod.is("GroundedGrim")) {
                grimState.update();
            } else {
                grimState.refresh();
            }
            if (!matches() || mc.player == null || mc.world == null || !mc.player.isGliding()) {
                grimGlideState.update();
            } else if (hasTarget()) {
                grimGlideState.handlePlayer(mc.player);
            }
        } else {
            grimGlideState.update();
            grimState.refresh();
        }
    }

    @EventInit
    public void onPostPacketSend(EventPacketPostSend event) {
        if (mod.is("GroundedGrim")) {
            grimState.handlePacket(event.getPacket());
        }
        if (mc.isOnThread() && event.getPacket() instanceof PlayerMoveC2SPacket playerPacket && playerPacket.changesPosition()) {
            clearText(
                "sent-position packetYaw=" + playerPacket.getYaw(Float.NaN) + " packetPitch=" + playerPacket.getPitch(Float.NaN),
                mc.player == null ? null : mc.player.getVelocity(),
                new Vec3d(playerPacket.getX(0.0), playerPacket.getY(0.0), playerPacket.getZ(0.0)));
        }
    }

    @EventInit
    public void onPacketReceive(EventPacket event) {
        if (!event.isReceive()) return;
        if (mod.is("GroundedGrim")) {
            grimState.processPacket(event.getPacket());
        }
        if (event.getPacket() instanceof PlayerPositionLookS2CPacket) {
            mc.execute(() -> grimGlideState.update());
        }
        if (event.getPacket() instanceof GameMessageS2CPacket chatPacket) {
            String text = chatPacket.content().getString();
            String otherText = text.replaceAll("§.", "").toLowerCase(Locale.ROOT);
            if (otherText.contains("grim") && otherText.contains("failed simulation")) {
                mc.execute(() -> handleText(text));
            }
        }
    }

    @EventInit
    public void onPostMotion(EventPostMotion event) {
        if (!shouldApply() && matches() && mc.player != null) {
            grimGlideState.handlePlayer(mc.player, event);
        }
    }

    /** Firework-boost hook target: called from calcGlidingVelocity return path. */
    public Vec3d onGlidingVelocity(Vec3d velocity) {
        if (!enable || mc.player == null || mc.world == null || !mc.player.isGliding()) return velocity;
        if (shouldApply() || isVisibleMode()) {
            return velocity;
        }
        if (!matches() || mc.player == null || hasTarget()) {
            if (adaptatsiyaSkorosti.get()) {
                double value = calculate();
                if (value >= 0.0) {
                    grimGlideState.update();
                    grimState.refresh();
                    Vec3d adapted = resolveVec(velocity, value);
                    clearText("travel", velocity, adapted);
                    return adapted;
                }
                if (!canRun()) {
                    grimGlideState.update();
                    grimState.refresh();
                    return velocity;
                }
            }
            if (mod.is("GroundedGrim")) {
                Vec3d grounded = grimState.onElytraMove(velocity);
                clearText("travel", velocity, grounded);
                return grounded;
            }
            if (matches() && mc.player != null) {
                Vec3d boosted = grimGlideState.applyElytraMove(mc.player, velocity);
                if (isValidMode()) {
                    boosted = interpolateVec(boosted, mc.player.getYaw(), mc.player.getPitch());
                }
                clearText("travel", velocity, boosted);
                return boosted;
            }
        }
        return velocity;
    }

    private static Vec3d interpolateVec(Vec3d vec, float value, float delta) {
        if (vec.horizontalLengthSquared() <= 4.0) {
            return vec;
        }
        float alpha = MathHelper.wrapDegrees(value);
        float scale = Math.min(Math.abs(alpha + 43.0F), Math.abs(alpha + 25.0F));
        scale = Math.min(scale, Math.abs(alpha + 35.0F));
        scale = Math.min(scale, Math.min(Math.abs(alpha + 88.0F), Math.abs(alpha + 50.0F)));
        float offset = Math.min(Math.abs(delta - 30.0F), Math.abs(delta - 34.0F));
        offset = Math.min(offset, Math.min(Math.abs(delta - 36.0F), Math.abs(delta - 37.0F)));
        float factor = Math.min(scale, offset);
        if (factor >= 3.0F) {
            return vec;
        }
        double ratio = Math.max(0.0, (factor - 1.0) * 0.5);
        double dist = MathHelper.lerp(ratio * ratio * (3.0 - 2.0 * ratio), 2.0 / vec.horizontalLength(), 1.0);
        return new Vec3d(vec.x * dist, vec.y, vec.z * dist);
    }

    private boolean canRun() {
        if (mc.player != null && mc.world != null && mc.player.isGliding()) {
            for (Entity entity : mc.world.getEntities()) {
                if (entity instanceof FireworkRocketEntity rocket && rocket.isAlive() && ((realclient.mixin.FireworkRocketShooterAccessor) (Object) rocket).realclient$getShooter() == mc.player) {
                    return true;
                }
            }
            return false;
        } else {
            return false;
        }
    }

    private double calculate() {
        if (mc.player != null && mc.world != null && mc.player.isGliding()) {
            AttackAura aura = AttackAura.getInstance();
            LivingEntity entity = aura == null ? null : aura.getTarget();
            if (aura != null && aura.enable
                && entity != null
                && entity.isAlive()
                && !entity.isRemoved()
                && entity.getEntityWorld() == mc.world
                && !(mc.player.distanceTo(entity) > distanceDoTargets.get())) {
                Vec3d vec = entity.getVelocity();
                double value = vec.length();
                return Double.isFinite(value) ? value : -1.0;
            } else {
                return -1.0;
            }
        } else {
            return -1.0;
        }
    }

    private float calculate(float value) {
        float delta = value % 180.0F;
        if (delta > 90.0F) {
            delta -= 180.0F;
        } else if (delta < -90.0F) {
            delta += 180.0F;
        }
        return delta;
    }

    private boolean hasTarget() {
        boolean flag = mod.is("ReallyWorldNew");
        if (!flag || !mc.player.isTouchingWater() && (!(mc.player.getPitch() < 3.0F) || mc.player.hasStatusEffect(StatusEffects.SLOW_FALLING))) {
            grimGlideState.update(!flag);
            grimGlideState.update(!flag && naborThroughRazgon.get(), razgonBlokTik.get().floatValue());
            return true;
        } else {
            grimGlideState.update();
            return false;
        }
    }

    @Override
    public void load(com.google.gson.JsonObject object) {
        super.load(object);
        if (mod.is("Тестовый")) mod.set("ReallyWorld");
        if (mod.is("ReallyWorld 1.16.5")) mod.set("ReallyWorld");
        if (mod.is("ReallyWorld 1.21.11")) mod.set("ReallyWorld");
    }

    /**
     * Firework-boost hook (source FireworkBoostEvent.interpolateFireworkBoostEvent +
     * onFireworkBoostEvent, simplified to the Yarn mixin route): returns the boost
     * velocity to ADD to the player velocity, or null to keep vanilla addition.
     * Called from ElytraTargetFireworkMixin's WrapOperation on the first Vec3d.add.
     */
    public Vec3d onFireworkBoost(Vec3d lookVec, Vec3d currentVelocity) {
        if (!enable || mc.player == null || mc.world == null || !mc.player.isGliding() || shouldApply() || isVisibleMode()) {
            return null;
        }
        if (!matches() || hasTarget()) {
            if (adaptatsiyaSkorosti.get()) {
                double value = calculate();
                if (value >= 0.0) {
                    grimGlideState.update();
                    grimState.refresh();
                    Vec3d adapted = resolveVec(currentVelocity, value);
                    clearText("rocket", currentVelocity, adapted);
                    return adapted.subtract(currentVelocity);
                }
            }
            if (mod.is("GroundedGrim")) {
                grimState.onFireworkBoost(currentVelocity);
                return null;
            }
            if (matches() && !mc.player.isTouchingWater()) {
                Vec3d boosted = grimGlideState.applyFireworkBoost(mc.player, lookVec, currentVelocity);
                if (boosted == null) {
                    return null;
                }
                if (isValidMode()) {
                    boosted = interpolateVec(boosted, mc.player.getYaw(), mc.player.getPitch());
                }
                clearText("rocket", currentVelocity, boosted);
                return boosted.subtract(currentVelocity);
            }
            return null;
        }
        // Table modes (BravoHvH/Custom): factors from fireworkBoostFactors.
        float[] factors = fireworkBoostFactors(mc.player.getYaw(), mc.player.getPitch());
        Vec3d result = currentVelocity.add(
            lookVec.x * 0.1 + (lookVec.x * factors[0] - currentVelocity.x) * 0.5,
            lookVec.y * 0.1 + (lookVec.y * factors[1] - currentVelocity.y) * 0.5,
            lookVec.z * 0.1 + (lookVec.z * factors[0] - currentVelocity.z) * 0.5);
        clearText("rocket", currentVelocity, result);
        return result.subtract(currentVelocity);
    }

    /** Source measure(): synthetic firework event factor (value field after table lookup). */
    public float measure() {
        if (mc.player == null || mc.world == null) {
            return 1.5F;
        }
        return fireworkBoostFactors(mc.player.getYaw(), mc.player.getPitch())[0];
    }

    /** Firework boost factor table (verbatim BravoHvH/Custom logic). */
    public float[] fireworkBoostFactors(float yaw, float pitch) {
        float delta = MathHelper.wrapDegrees(yaw);
        float alpha = pitch;
        float scale = calculate(delta);
        float offset = Math.abs(scale);
        float factor = 1.5F;
        float ratio = 1.5F;
        if (offset > 45.0F) offset = 90.0F - offset;
        float dist = calculate(alpha);
        float coord = Math.abs(dist);
        if (coord > 45.0F) coord = 90.0F - coord;
        if (mod.is("BravoHvH")) {
            if (offset <= 5.0F && coord <= 5.0F) factor = 1.64F;
            else if (offset <= 10.0F && coord <= 10.0F) factor = 1.67F;
            else if (offset <= 15.0F && coord <= 15.0F) factor = 1.68F;
            else if (offset <= 20.0F && coord <= 20.0F) factor = 1.73F;
            else if (offset <= 25.0F && coord <= 25.0F) factor = 1.77F;
            else if (offset <= 30.0F && coord <= 30.0F) factor = 1.87F;
            else if (offset <= 35.0F && coord <= 35.0F) factor = 2.01F;
            else if (offset <= 40.0F && coord <= 40.0F) factor = 2.05F;
            else if (offset <= 45.0F || coord <= 45.0F) factor = 2.05F;
            if (coord <= 5.0F) ratio = 1.65F;
            else if (coord <= 10.0F) ratio = 1.7F;
            else if (coord <= 15.0F) ratio = 1.71F;
            else if (coord <= 20.0F) ratio = 1.74F;
            else if (coord <= 25.0F) ratio = 1.79F;
            else if (coord <= 30.0F) ratio = 1.91F;
            else if (coord <= 35.0F) ratio = 2.01F;
            else if (coord <= 40.0F) ratio = 2.02F;
            else ratio = 2.02F;
        }
        if (mod.is("Custom") && test.get()) {
            int count = MathHelper.clamp(Math.round(offset), 0, 45);
            int index = MathHelper.clamp(Math.round(coord), 0, 45);
            factor = sliderSettings[count].get().floatValue();
            ratio = currentSliderSettings[index].get().floatValue();
        } else if (mod.is("Custom")) {
            if (offset <= 5.0F && coord <= 5.0F) factor = poX.get().floatValue();
            else if (offset <= 10.0F && coord <= 10.0F) factor = poXOption.get().floatValue();
            else if (offset <= 15.0F && coord <= 15.0F) factor = poXSetting.get().floatValue();
            else if (offset <= 20.0F && coord <= 20.0F) factor = currentSliderSetting.get().floatValue();
            else if (offset <= 25.0F && coord <= 25.0F) factor = lastSliderSetting.get().floatValue();
            else if (offset <= 30.0F && coord <= 30.0F) factor = nextSliderSetting.get().floatValue();
            else if (offset <= 35.0F && coord <= 35.0F) factor = prevSliderSetting.get().floatValue();
            else if (offset <= 40.0F && coord <= 40.0F) factor = activeSliderSetting.get().floatValue();
            else if (offset <= 45.0F || coord <= 45.0F) factor = pendingSliderSetting.get().floatValue();
            if (coord <= 5.0F) ratio = poY.get().floatValue();
            else if (coord <= 10.0F) ratio = poYOption.get().floatValue();
            else if (coord <= 15.0F) ratio = poYSetting.get().floatValue();
            else if (coord <= 20.0F) ratio = cachedSliderSetting.get().floatValue();
            else if (coord <= 25.0F) ratio = defaultSliderSetting.get().floatValue();
            else if (coord <= 30.0F) ratio = targetSliderSetting.get().floatValue();
            else if (coord <= 35.0F) ratio = primarySliderSetting.get().floatValue();
            else if (coord <= 40.0F) ratio = secondarySliderSetting.get().floatValue();
            else ratio = fallbackSliderSetting.get().floatValue();
            if (ratio > factor) factor = ratio;
        }
        return new float[]{factor, ratio};
    }

    private void clearText(String text, Vec3d vec, Vec3d otherVec) {
        if (mc.player != null && mc.world != null) {
            if (obj != mc.world) {
                queue.clear();
                obj = mc.world;
            }
            if (mc.player.isGliding()) {
                if (queue.size() == 80) {
                    queue.removeFirst();
                }
                AttackAura attackAuraModule = AttackAura.getInstance();
                LivingEntity entity = attackAuraModule == null ? null : attackAuraModule.getTarget();
                queue.addLast(
                    "tick=" + mc.player.age
                        + " stage=" + text
                        + " mode=" + mod.get()
                        + " adaptation=" + adaptatsiyaSkorosti.get()
                        + " limit=" + calculate()
                        + " range=" + distanceDoTargets.get()
                        + " aura=" + (attackAuraModule != null && attackAuraModule.enable)
                        + " target=" + (entity == null ? "none" : entity.getId())
                        + " distance=" + (entity == null ? -1.0F : mc.player.distanceTo(entity))
                        + " yaw=" + mc.player.getYaw()
                        + " pitch=" + mc.player.getPitch()
                        + " position=" + mc.player.getEntityPos()
                        + " motion=" + mc.player.getVelocity()
                        + " input=" + vec
                        + " output=" + otherVec
                        + " water=" + mc.player.isTouchingWater()
                        + " collision=" + mc.player.horizontalCollision);
            }
        } else {
            queue.clear();
            obj = null;
        }
    }

    private void handleText(String text) {
        if (enable && mc.player != null && mc.world != null && obj == mc.world && !queue.isEmpty()) {
            String otherText = " " + mc.player.getName().getString().toLowerCase(Locale.ROOT) + " failed simulation";
            if ("position correction".equals(text) || text.toLowerCase(Locale.ROOT).contains(otherText)) {
                long time = System.nanoTime();
                if (timestamp == 0L || time - timestamp >= 1000000000L) {
                    timestamp = time;
                    List<String> list = realclient.RealClient.get == null || realclient.RealClient.get.manager == null
                        ? List.of()
                        : realclient.RealClient.get.manager.getModules().stream().filter(module -> module.enable).map(module -> module.name).toList();
                    BOOST_LOGGER.info("[BOOST-SIMULATION] alert={} activeModules={}", text, list);
                    for (String nextText : queue) {
                        BOOST_LOGGER.info("[BOOST-TRACE] {}", nextText);
                    }
                }
            }
        }
    }

    @EventInit
    public void onRender2D(RenderEvent event) {
        if (risovatTekuschiyYaw.get() && mc.player != null && mc.world != null) {
            int count = (int) this.calculate(mc.player.getYaw());
            int index = (int) this.calculate(mc.player.getPitch());
            this.cacheEntry.update(count);
            this.cacheEntryValue.update(index);
            float value = event.viewportWidth() / 2.0F;
            float delta = event.viewportHeight() / 2.0F;
            drawCacheText(event, "Yaw: ", this.cacheEntry, value, delta + 40.0F);
            drawCacheText(event, "Pitch: ", this.cacheEntryValue, value, delta + 70.0F);
        }
    }

    private void drawCacheText(RenderEvent event, String text, CacheEntry otherCacheEntry, float value, float delta) {
        String otherText = otherCacheEntry.readText();
        String nextText = text + otherText + "°";
        Renderer2D renderer = event.renderer();
        FontObject font = event.defaultFont();
        float alpha = value - renderer.measureText(font, nextText, 20.0F).width / 2.0F;
        int count = 0xFFEBEBEB;
        renderer.text(font, alpha, delta, 20.0F, text, count);
        float scale = alpha + renderer.measureText(font, text, 20.0F).width;
        long time = System.nanoTime();
        for (int i = 0; i < otherCacheEntry.states.size(); i++) {
            State state = otherCacheEntry.states.get(i);
            float offset = scale + renderer.measureText(font, otherText.substring(0, i), 20.0F).width;
            float factor = state.computeTime(time);
            float ratio = 1.0F - (float) Math.pow(1.0F - factor, 3.0);
            if (factor < 1.0F) {
                // Source also mixes the incoming char toward the theme MAIN colour; plain fade here.
                renderer.text(font, offset, delta + ratio * 6.0F, 20.0F, state.text, fadeColor(count, 1.0F - ratio));
                renderer.text(font, offset, delta - 6.0F + ratio * 6.0F, 20.0F, state.label, fadeColor(count, ratio));
            } else {
                renderer.text(font, offset, delta, 20.0F, state.label, count);
            }
        }
        float coord = scale + renderer.measureText(font, otherText, 20.0F).width;
        renderer.text(font, coord, delta, 20.0F, "°", count);
    }

    private static int fadeColor(int argb, float alpha) {
        int a = MathHelper.clamp(Math.round(alpha * 255.0F), 0, 255);
        return (a << 24) | (argb & 0xFFFFFF);
    }

    private static final class State {
        private String text;
        private String label;
        private long elapsedMs;

        private void update(char ch, long time) {
            String otherText = Character.toString(ch);
            if (!this.label.equals(otherText)) {
                this.text = this.label;
                this.label = otherText;
                this.elapsedMs = time;
            }
        }

        private State(char ch) {
            this.text = Character.toString(ch);
            this.label = this.text;
            this.elapsedMs = 0L;
        }

        private float computeTime(long time) {
            if (this.elapsedMs == 0L) {
                return 1.0F;
            }
            float value = (float) (time - this.elapsedMs) / 1.9E8F;
            return Math.max(0.0F, Math.min(1.0F, value));
        }
    }

    private static final class CacheEntry {
        private final List<State> states = new ArrayList<>();
        private String text = "";
        private Integer count;

        private void processText(String otherText) {
            if (otherText.length() != this.states.size()) {
                this.text = otherText;
                this.clearText(otherText);
            } else {
                long time = System.nanoTime();
                for (int i = 0; i < otherText.length(); i++) {
                    this.states.get(i).update(otherText.charAt(i), time);
                }
                this.text = otherText;
            }
        }

        private void update(int index) {
            String otherText = Integer.toString(index);
            if (this.text.isEmpty()) {
                this.text = otherText;
                this.clearText(otherText);
            } else {
                this.count = this.text.equals(otherText) ? null : index;
                if (!this.matches() && this.count != null) {
                    String nextText = Integer.toString(this.count);
                    this.count = null;
                    this.processText(nextText);
                }
            }
        }

        private boolean matches() {
            long time = System.nanoTime();
            for (State state : this.states) {
                if (state.computeTime(time) < 1.0F) {
                    return true;
                }
            }
            return false;
        }

        private String readText() {
            return this.text;
        }

        private void clearText(String otherText) {
            this.states.clear();
            for (int i = 0; i < otherText.length(); i++) {
                this.states.add(new State(otherText.charAt(i)));
            }
        }
    }
}
