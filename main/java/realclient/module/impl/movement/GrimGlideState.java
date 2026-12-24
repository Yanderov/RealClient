package realclient.module.impl.movement;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import realclient.event.player.EventPostMotion;
import realclient.mixin.LivingEntityPhysicsAccessor;

/**
 * Yarn port of Dimasik's GrimGlideState (+ GrimGlideEntry): ReallyWorld glide-velocity
 * reconstruction from the previous tick's tracked velocity/look state.
 * Deviations vs source: Dimasik's NetworkHandler connection-bounds rotation is replaced
 * by the local player's lastYaw/lastPitch; ElytraMoveEvent/FireworkBoostEvent mutation is
 * expressed as returned Vec3d (null = keep current); MotionEvent.Post guards are dropped
 * (RealClient EventPostMotion is stateless).
 */
@Environment(EnvType.CLIENT)
public final class GrimGlideState {
    private final Entry grimGlideEntry = new Entry();
    private PlayerEntity player;
    private Vec3d vec;
    private boolean enabled;
    private boolean active;
    private Object obj;
    private double amount = 1.8;
    private PlayerEntity currentPlayer;
    private Object object;
    private int count;
    private double progress;

    private static double gravityOf(PlayerEntity player) {
        return ((LivingEntityPhysicsAccessor) (Object) player).silentrot$getEffectiveGravity();
    }

    private static boolean isVecValid(Vec3d vec) {
        return vec != null && Double.isFinite(vec.x) && Double.isFinite(vec.y) && Double.isFinite(vec.z);
    }

    private static double calculateVec(Vec3d otherVec, float value, double delta, MinEntry minEntry, double alpha, double scale) {
        if (scale - alpha < 1.0E-10) {
            return -1.0;
        }
        Vec3d nextVec = parseVec(otherVec.multiply(alpha), otherVec, value, delta);
        Vec3d prevVec = parseVec(otherVec.multiply(scale), otherVec, value, delta);
        Vec3d curVec = prevVec.subtract(nextVec).multiply(1.0 / (scale - alpha));
        Vec3d tmpVec = nextVec.subtract(curVec.multiply(alpha));
        double[] doubles = new double[]{alpha, scale};
        return isDoublesValid(doubles, curVec.x, tmpVec.x, minEntry.min.x, minEntry.max.x)
                && isDoublesValid(doubles, curVec.y, tmpVec.y, minEntry.min.y, minEntry.max.y)
                && isDoublesValid(doubles, curVec.z, tmpVec.z, minEntry.min.z, minEntry.max.z)
            ? doubles[1]
            : -1.0;
    }

    private static boolean isDoublesValid(double[] doubles, double value, double delta, double alpha, double scale) {
        if (!(Math.abs(value) < 1.0E-10)) {
            double offset = (alpha - delta) / value;
            double factor = (scale - delta) / value;
            doubles[0] = Math.max(doubles[0], Math.min(offset, factor));
            doubles[1] = Math.min(doubles[1], Math.max(offset, factor));
            return doubles[0] <= doubles[1];
        } else {
            return delta >= alpha && delta <= scale;
        }
    }

    /** Returns the replacement glide velocity, or {@code current} when unchanged. */
    public Vec3d applyElytraMove(PlayerEntity otherPlayer, Vec3d current) {
        if (this.active && otherPlayer.getPitch() < 0.0F) {
            this.grimGlideEntry.refresh();
            return current;
        }
        double value = this.enabled ? this.calculatePlayer(otherPlayer) : 1.0;
        Vec3d otherVec = this.grimGlideEntry.findVec(otherPlayer, otherPlayer.age);
        if (otherVec != null && otherPlayer.isGliding()) {
            Vec3d nextVec = otherPlayer.getRotationVec(1.0F);
            Vec3d prevVec = findVec(otherPlayer, nextVec, otherVec);
            if (prevVec != null) {
                double delta = prevVec.y <= 0.0 && otherPlayer.hasStatusEffect(StatusEffects.SLOW_FALLING)
                    ? Math.min(gravityOf(otherPlayer), 0.01)
                    : gravityOf(otherPlayer);
                Vec3d curVec = parseVec(prevVec, nextVec.normalize(), otherPlayer.getPitch(), delta);
                return this.enabled ? resolveVec(current, curVec, value, this.amount) : curVec;
            }
        }
        return current;
    }

    /** Four-arg source overload (look/pitch supplied by caller); returns replacement or {@code current}. */
    public Vec3d applyElytraMove(PlayerEntity otherPlayer, Vec3d otherVec, float value, Vec3d current) {
        if (otherPlayer.isGliding() && isVecValid(otherVec)) {
            Vec3d nextVec = this.grimGlideEntry.resolveVec(otherPlayer, otherPlayer.age);
            if (nextVec == null) {
                nextVec = otherPlayer.getVelocity();
            }
            Vec3d prevVec = loadVec(otherPlayer, otherVec, nextVec, value);
            if (prevVec != null) {
                double delta = gravityOf(otherPlayer);
                if (prevVec.y <= 0.0 && otherPlayer.hasStatusEffect(StatusEffects.SLOW_FALLING)) {
                    delta = Math.min(delta, 0.01);
                }
                return parseVec(prevVec, otherVec.normalize(), value, delta);
            }
        }
        return current;
    }

    /** Returns the replacement boost velocity, or null to keep the current one. */
    public Vec3d applyFireworkBoost(PlayerEntity otherPlayer, Vec3d lookVec, Vec3d currentVel) {
        if (!otherPlayer.isGliding()) {
            return null;
        }
        if (this.active && otherPlayer.getPitch() < 0.0F) {
            this.grimGlideEntry.refresh();
            if (isVecValid(lookVec) && isVecValid(currentVel) && Float.isFinite(otherPlayer.getPitch())) {
                float value = otherPlayer.getPitch() % 180.0F;
                if (value > 90.0F) {
                    value -= 180.0F;
                } else if (value < -90.0F) {
                    value += 180.0F;
                }
                value = Math.abs(value);
                if (value > 45.0F) {
                    value = 90.0F - value;
                }
                float delta = value <= 15.0F ? 1.5F : 1.58F;
                return currentVel.add(
                    lookVec.x * 0.1 + (lookVec.x * delta - currentVel.x) * 0.5,
                    lookVec.y * 0.1 + (lookVec.y * delta - currentVel.y) * 0.5,
                    lookVec.z * 0.1 + (lookVec.z * delta - currentVel.z) * 0.5
                );
            }
            return null;
        }
        double alpha = this.enabled ? this.calculatePlayer(otherPlayer) : 1.0;
        Vec3d prevVec = this.enabled ? extractVec(lookVec, currentVel) : null;
        Vec3d curVec = this.grimGlideEntry.resolveVec(otherPlayer, otherPlayer.age);
        if (curVec == null) {
            return this.enabled ? prevVec : buildVec(lookVec, currentVel);
        }
        Vec3d tmpVec = findVec(otherPlayer, lookVec, curVec);
        if (tmpVec != null) {
            this.grimGlideEntry.update(otherPlayer, otherPlayer.age, curVec);
            return this.enabled ? resolveVec(prevVec, tmpVec, alpha, this.amount) : tmpVec;
        }
        return this.enabled ? prevVec : buildVec(lookVec, currentVel);
    }

    private static Vec3d findVec(PlayerEntity otherPlayer, Vec3d otherVec, Vec3d nextVec) {
        return loadVec(otherPlayer, otherVec, nextVec, otherPlayer.getPitch());
    }

    public void update(boolean flag) {
        if (this.active != flag) {
            this.update();
            this.active = flag;
        }
    }

    public void update() {
        this.grimGlideEntry.update();
        this.player = null;
        this.vec = null;
        this.obj = null;
        this.currentPlayer = null;
        this.object = null;
        this.progress = 0.0;
    }

    public void update(boolean flag, double value) {
        double delta = Double.isFinite(value) ? MathHelper.clamp(value, 0.8, 4.0) : 1.8;
        if (this.enabled != flag || this.amount != delta) {
            this.update();
            this.enabled = flag;
            this.amount = delta;
        }
    }

    public void handlePlayer(PlayerEntity otherPlayer, EventPostMotion post) {
        if (otherPlayer == this.player && this.vec != null) {
            this.grimGlideEntry.handleVec(otherPlayer, otherPlayer.age, otherPlayer.getEntityPos().subtract(this.vec));
        }
    }

    public void handlePlayer(PlayerEntity otherPlayer) {
        if (this.active && otherPlayer instanceof ClientPlayerEntity nextPlayer && this.obj != nextPlayer.networkHandler) {
            this.update();
            this.obj = nextPlayer.networkHandler;
        }
        if (this.enabled) {
            this.calculatePlayer(otherPlayer);
        }
        this.player = otherPlayer;
        this.vec = otherPlayer.getEntityPos();
    }

    private double calculatePlayer(PlayerEntity otherPlayer) {
        if (this.currentPlayer != otherPlayer || this.object != otherPlayer.getEntityWorld() || otherPlayer.age < this.count || (long) otherPlayer.age - this.count > 1L) {
            this.grimGlideEntry.update();
            this.currentPlayer = otherPlayer;
            this.object = otherPlayer.getEntityWorld();
            this.count = otherPlayer.age - 1;
            this.progress = 0.0;
        }
        double value = calculate(otherPlayer.getPitch(), otherPlayer.getVelocity().y);
        if (this.count != otherPlayer.age) {
            this.count = otherPlayer.age;
            this.progress = this.progress + MathHelper.clamp(value - this.progress, -0.35, 0.12);
        }
        return Math.min(this.progress, value);
    }

    private static Vec3d loadVec(PlayerEntity otherPlayer, Vec3d otherVec, Vec3d nextVec, float value) {
        Vec3d prevVec = otherVec;
        if (otherPlayer instanceof ClientPlayerEntity) {
            prevVec = Vec3d.fromPolar(otherPlayer.lastPitch, otherPlayer.lastYaw);
        }
        return formatVec(otherVec, prevVec, nextVec, value, gravityOf(otherPlayer), otherPlayer.hasStatusEffect(StatusEffects.SLOW_FALLING));
    }

    static Vec3d createVec(Vec3d otherVec, Vec3d nextVec) {
        if (isVecValid(otherVec) && isVecValid(nextVec)) {
            Vec3d prevVec = nextVec.subtract(otherVec);
            double value = prevVec.length();
            return value > 0.06 ? otherVec.add(prevVec.multiply(0.06 / value)) : nextVec;
        } else {
            return otherVec;
        }
    }

    static Vec3d formatVec(Vec3d otherVec, Vec3d nextVec, Vec3d prevVec, float value, double delta, boolean flag) {
        if (isVecValid(otherVec) && isVecValid(nextVec) && isVecValid(prevVec) && Float.isFinite(value) && Double.isFinite(delta) && !(delta < 0.0) && !(otherVec.lengthSquared() < 1.0E-10)) {
            otherVec = otherVec.normalize();
            nextVec = nextVec.lengthSquared() < 1.0E-10 ? otherVec : nextVec.normalize();
            MinEntry minEntry = computeMinEntry(otherVec, nextVec, prevVec, value, delta, flag);
            double alpha = flag && otherVec.y <= 0.0 ? Math.min(delta, 0.01) : delta;
            double scale = value * (float) (Math.PI / 180.0);
            double offset = Math.cos(scale);
            double factor = alpha * (-1.0 + offset * offset * 0.75);
            double ratio = otherVec.y > 1.0E-10 ? MathHelper.clamp(-factor / otherVec.y, 0.0, 4.0) : 4.0;
            double dist = calculateVec(otherVec, value, alpha, minEntry, 0.0, ratio);
            if (ratio < 4.0) {
                dist = Math.max(dist, calculateVec(otherVec, value, alpha, minEntry, ratio, 4.0));
            }
            return dist > 0.0 ? otherVec.multiply(dist * 0.9999999999) : null;
        } else {
            return null;
        }
    }

    private static double measure(double value, double delta) {
        return Math.max(-1.7, 1.7 * (Math.min(-0.05, value) + Math.min(-0.05, delta))) + 0.003;
    }

    private static double estimate(double value, double delta) {
        return Math.min(1.7, 1.7 * (Math.max(0.05, value) + Math.max(0.05, delta))) - 0.003;
    }

    static Vec3d extractVec(Vec3d otherVec, Vec3d nextVec) {
        return isVecValid(otherVec) && isVecValid(nextVec)
            ? nextVec.add(otherVec.x * 0.1 + (otherVec.x * 1.5 - nextVec.x) * 0.5, otherVec.y * 0.1 + (otherVec.y * 1.5 - nextVec.y) * 0.5, otherVec.z * 0.1 + (otherVec.z * 1.5 - nextVec.z) * 0.5)
            : null;
    }

    static double calculate(float value, double delta) {
        if (Float.isFinite(value) && Double.isFinite(delta)) {
            double alpha = MathHelper.clamp((value + 6.0) / 6.0, 0.0, 1.0);
            double scale = MathHelper.clamp(1.0 - Math.max(0.0, delta) / 0.04, 0.0, 1.0);
            double offset = Math.min(alpha, scale);
            return offset * offset * (3.0 - 2.0 * offset);
        } else {
            return 0.0;
        }
    }

    static Vec3d parseVec(Vec3d otherVec, Vec3d nextVec, float value, double delta) {
        float alpha = value * (float) (Math.PI / 180.0);
        double scale = Math.hypot(nextVec.x, nextVec.z);
        double offset = Math.hypot(otherVec.x, otherVec.z);
        double factor = Math.cos(alpha);
        double ratio = factor * factor;
        otherVec = otherVec.add(0.0, delta * (-1.0 + ratio * 0.75), 0.0);
        if (otherVec.y < 0.0 && scale > 0.0) {
            double dist = otherVec.y * -0.1 * ratio;
            otherVec = otherVec.add(nextVec.x * dist / scale, dist, nextVec.z * dist / scale);
        }
        if (alpha < 0.0F && scale > 0.0) {
            double coord = offset * -MathHelper.sin(alpha) * 0.04;
            otherVec = otherVec.add(-nextVec.x * coord / scale, coord * 3.2, -nextVec.z * coord / scale);
        }
        if (scale > 0.0) {
            otherVec = otherVec.add((nextVec.x / scale * offset - otherVec.x) * 0.1, 0.0, (nextVec.z / scale * offset - otherVec.z) * 0.1);
        }
        return otherVec.multiply(0.99, 0.98, 0.99);
    }

    static MinEntry computeMinEntry(Vec3d otherVec, Vec3d nextVec, Vec3d prevVec, float value, double delta, boolean flag) {
        MinEntry minEntry = computeMinEntry(otherVec, nextVec);
        double alpha = flag && prevVec.y <= 0.0 ? Math.min(delta, 0.01) : delta;
        Vec3d curVec = parseVec(prevVec, otherVec, value, alpha);
        return new MinEntry(
            curVec.add(Math.min(0.0, minEntry.min.x - prevVec.x), Math.min(0.0, minEntry.min.y - prevVec.y), Math.min(0.0, minEntry.min.z - prevVec.z)),
            curVec.add(Math.max(0.0, minEntry.max.x - prevVec.x), Math.max(0.0, minEntry.max.y - prevVec.y), Math.max(0.0, minEntry.max.z - prevVec.z))
        );
    }

    static MinEntry computeMinEntry(Vec3d otherVec, Vec3d nextVec) {
        return new MinEntry(
            new Vec3d(measure(otherVec.x, nextVec.x), measure(otherVec.y, nextVec.y), measure(otherVec.z, nextVec.z)),
            new Vec3d(estimate(otherVec.x, nextVec.x), estimate(otherVec.y, nextVec.y), estimate(otherVec.z, nextVec.z))
        );
    }

    static Vec3d buildVec(Vec3d otherVec, Vec3d nextVec) {
        if (isVecValid(otherVec) && isVecValid(nextVec)) {
            Vec3d prevVec = nextVec.add(
                otherVec.x * 0.1 + (otherVec.x * 1.5 - nextVec.x) * 0.5, otherVec.y * 0.1 + (otherVec.y * 1.5 - nextVec.y) * 0.5, otherVec.z * 0.1 + (otherVec.z * 1.5 - nextVec.z) * 0.5
            );
            return prevVec.lengthSquared() >= nextVec.lengthSquared() ? prevVec : nextVec;
        } else {
            return null;
        }
    }

    static Vec3d resolveVec(Vec3d otherVec, Vec3d nextVec, double value, double delta) {
        if (isVecValid(otherVec) && isVecValid(nextVec) && Double.isFinite(value) && Double.isFinite(delta) && !(value <= 0.0)) {
            double alpha = Math.min(value, 1.0);
            double scale = otherVec.x + (nextVec.x - otherVec.x) * alpha;
            double offset = otherVec.z + (nextVec.z - otherVec.z) * alpha;
            double factor = Math.hypot(otherVec.x, otherVec.z);
            double ratio = Math.hypot(scale, offset);
            double dist = Math.max(factor, Math.max(0.0, delta));
            if (ratio > dist && ratio > 1.0E-10) {
                scale *= dist / ratio;
                offset *= dist / ratio;
            }
            return new Vec3d(scale, otherVec.y, offset);
        } else {
            return otherVec;
        }
    }

    record MinEntry(Vec3d min, Vec3d max) {
        boolean contains(Vec3d otherVec) {
            return otherVec.x >= this.min.x - 1.0E-10
                && otherVec.x <= this.max.x + 1.0E-10
                && otherVec.y >= this.min.y - 1.0E-10
                && otherVec.y <= this.max.y + 1.0E-10
                && otherVec.z >= this.min.z - 1.0E-10
                && otherVec.z <= this.max.z + 1.0E-10;
        }
    }

    /** GrimGlideEntry port (verbatim). */
    static final class Entry {
        private Object obj;
        private int count;
        private Vec3d vec;
        private Object object;
        private int total;
        private Vec3d vec3;

        private static boolean isCountValid(int index, int size) {
            long time = (long) index - size;
            return time >= 0L && time <= 1L;
        }

        void update(Object otherObj, int index, Vec3d otherVec) {
            this.object = otherObj;
            this.total = index;
            this.vec3 = otherVec;
        }

        Vec3d findVec(Object otherObj, int index) {
            return otherObj == this.object && (long) index - this.total == 1L ? this.vec3 : null;
        }

        void update() {
            this.obj = null;
            this.vec = null;
            this.object = null;
            this.vec3 = null;
        }

        void refresh() {
            this.object = null;
            this.vec3 = null;
        }

        void handleVec(Object otherObj, int index, Vec3d otherVec) {
            if (otherObj != null && otherVec != null) {
                this.obj = otherObj;
                this.count = index;
                this.vec = otherVec;
            }
        }

        Vec3d resolveVec(Object otherObj, int index) {
            if (otherObj == this.object && index == this.total) {
                return this.vec3;
            } else {
                return otherObj == this.obj && isCountValid(index, this.count) ? this.vec : null;
            }
        }
    }
}
