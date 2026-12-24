package realclient.module.impl.combat;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

/**
 * Yarn port of Dimasik's AutoWebTrapState + the AimbotState/AimbotEntry prediction
 * subset it depends on (nested below). Velocity estimation, rotation model,
 * gravity/drag constants and timing formulas match the source verbatim.
 */
public final class AutoWebTrapState {
    public static final double AMOUNT = 3.0;
    private int count = Integer.MIN_VALUE;
    private BlockTarget blockTarget;
    private BlockTarget currentBlockTarget;

    public static Box resolveBounds(Box box, Vec3d vec, Vec3d otherVec) {
        return box.offset(otherVec.subtract(vec));
    }

    private AimbotEntryBlockTarget tickBlockTarget() {
        int index = this.blockTarget.velocity().lengthSquared() < 1.0E-8 ? 0 : (int) MathHelper.clamp(this.blockTarget.tick() - this.blockTarget.positionTick(), 0, 2);
        return new AimbotEntryBlockTarget(this.blockTarget.position(), this.blockTarget.velocity(), this.blockTarget.acceleration(), 0.0F, 0.0F, index);
    }

    public void update() {
        this.count = Integer.MIN_VALUE;
        this.blockTarget = this.currentBlockTarget = null;
    }

    public AimbotEntryBlockTarget tickBlockTarget(int index, int size, Vec3d vec, Vec3d otherVec) {
        if (this.blockTarget == null || index != this.count || size < this.blockTarget.tick() || size - this.blockTarget.tick() > 10 || vec.squaredDistanceTo(this.blockTarget.position()) > 256.0) {
            this.update();
            this.count = index;
            this.blockTarget = new BlockTarget(size, size, vec, resolveVec(otherVec, 6.0), Vec3d.ZERO);
            return this.tickBlockTarget();
        }

        if (size == this.blockTarget.tick() && vec.squaredDistanceTo(this.blockTarget.position()) < 1.0E-10) {
            return this.tickBlockTarget();
        }

        if (size > this.blockTarget.tick()) {
            this.currentBlockTarget = this.blockTarget;
        }

        BlockTarget otherBlockTarget = this.currentBlockTarget;
        if (otherBlockTarget == null) {
            this.blockTarget = new BlockTarget(size, size, vec, resolveVec(otherVec, 6.0), Vec3d.ZERO);
            return this.tickBlockTarget();
        }

        Vec3d nextVec = vec.subtract(otherBlockTarget.position());
        int width = Math.max(1, size - otherBlockTarget.positionTick());
        Vec3d prevVec = Vec3d.ZERO;
        int height = otherBlockTarget.positionTick();
        Vec3d curVec;
        if (nextVec.lengthSquared() > 1.0E-8) {
            curVec = resolveVec(nextVec.multiply(1.0 / width), 6.0);
            double value = curVec.x * otherBlockTarget.velocity().x + curVec.z * otherBlockTarget.velocity().z;
            if (value > 0.0) {
                Vec3d tmpVec = curVec.subtract(otherBlockTarget.velocity()).multiply(1.0 / width);
                if (tmpVec.x * curVec.x + tmpVec.z * curVec.z >= 0.0) {
                    prevVec = resolveVec(tmpVec, 0.3);
                }
            }

            height = size;
        } else {
            curVec = width >= 3 ? Vec3d.ZERO : otherBlockTarget.velocity();
            if (curVec.lengthSquared() < 1.0E-8) {
                height = size;
            }
        }

        this.blockTarget = new BlockTarget(size, height, vec, curVec, prevVec);
        return this.tickBlockTarget();
    }

    private static Vec3d resolveVec(Vec3d vec, double value) {
        double delta = vec.length();
        if (!Double.isFinite(delta)) {
            return Vec3d.ZERO;
        }
        return delta > value ? vec.multiply(value / delta) : vec;
    }

    public static TimingEntry computeTimingEntry(
            Box box,
            AimbotEntryBlockTarget otherBlockTarget,
            AimbotRotation rotation,
            double value,
            boolean flag,
            CollisionCallback callback,
            Predicate<Box> predicate) {
        double delta = MathHelper.clamp(value, 0.0, 8.0);
        double alpha = delta + otherBlockTarget.age() + 0.5 + (flag ? 1 : 0);
        double scale = Math.max(1.0, Math.ceil(delta)) + 1.0 + (flag ? 1 : 0);
        int index = (int) Math.ceil(alpha + 2.0 * scale + 3.0 + 1.0);
        List<Box> list = resolveItems(box, otherBlockTarget, rotation, index, callback, predicate);
        return new TimingEntry(list, alpha, scale);
    }

    private record BlockTarget(int tick, int positionTick, Vec3d position, Vec3d velocity, Vec3d acceleration) {
    }

    public record TimingEntry(List<Box> boxes, double leadTicks, double supportTicks) {
        public double readyAt(int index) {
            return this.leadTicks + Math.max(0, index - 1) * this.supportTicks;
        }
    }

    /** Dimasik AimbotEntry.BlockTarget. */
    public record AimbotEntryBlockTarget(Vec3d position, Vec3d velocity, Vec3d acceleration, float yawRate, float pitchRate, int age) {
    }

    /** Dimasik AimbotState.Rotation. */
    public record AimbotRotation(
            boolean grounded,
            boolean gliding,
            boolean flying,
            boolean fluid,
            boolean climbing,
            boolean slowFalling,
            int levitation,
            boolean boosted,
            double gravity,
            double horizontalDrag,
            double verticalDrag,
            double stepHeight,
            float yaw,
            float pitch) {
    }

    @FunctionalInterface
    public interface CollisionCallback {
        Vec3d findVec(Box box, Vec3d vec);
    }

    // ---- AimbotState.resolveItems / interpolateBounds (verbatim) ----

    public static List<Box> resolveItems(
            Box box,
            AimbotEntryBlockTarget blockTarget,
            AimbotRotation rotation,
            int count,
            CollisionCallback callback,
            Predicate<Box> predicate) {
        return interpolateBounds(box, blockTarget, rotation, count, rotation.boosted() ? 8 : 0, callback, predicate);
    }

    public static Vec3d resolveVecBoost(Vec3d vec, float yaw, float pitch) {
        return vec.multiply(0.5).add(Vec3d.fromPolar(pitch, yaw).multiply(0.85));
    }

    public static List<Box> interpolateBounds(
            Box box,
            AimbotEntryBlockTarget blockTarget,
            AimbotRotation rotation,
            int count,
            int index,
            CollisionCallback callback,
            Predicate<Box> predicate) {
        ArrayList<Box> list = new ArrayList<>();
        Box otherBox = box;
        Vec3d vec = blockTarget.velocity();
        boolean flag = rotation.grounded() && vec.y <= 0.03;
        boolean active = rotation.gliding();
        list.add(otherBox);

        for (int i = 1; i <= MathHelper.clamp(count, 0, 80); i++) {
            double value = 3.0 * (1.0 - Math.exp(-i / 3.0));
            float delta = rotation.yaw() + (float) (blockTarget.yawRate() * value);
            float alpha = MathHelper.clamp(rotation.pitch() + (float) (blockTarget.pitchRate() * value), -90.0F, 90.0F);
            double scale = rotation.slowFalling() && vec.y <= 0.0 ? Math.min(0.01, rotation.gravity()) : rotation.gravity();
            Vec3d otherVec;
            if (active && !flag && !rotation.fluid()) {
                boolean enabled = rotation.boosted() && i <= index;
                if (enabled) {
                    vec = resolveVecBoost(vec, delta, alpha);
                }

                otherVec = findVec(vec, delta, alpha, scale);
                if (!rotation.boosted()) {
                    Vec3d nextVec = findVec(blockTarget.velocity().subtract(blockTarget.acceleration()), rotation.yaw(), rotation.pitch(), scale);
                    Vec3d prevVec = blockTarget.velocity().subtract(nextVec);
                    if (prevVec.lengthSquared() < 0.16) {
                        otherVec = otherVec.add(prevVec.multiply(Math.exp(-i / 2.0)));
                    }
                }
            } else if (!rotation.flying() && !rotation.fluid()) {
                double offset = flag ? -0.08 : (vec.y - scale) * rotation.verticalDrag();
                if (rotation.levitation() >= 0) {
                    offset = (vec.y + (0.05 * (rotation.levitation() + 1) - vec.y) * 0.2) * rotation.verticalDrag();
                }

                double factor = Math.exp(-i / 2.0);
                double ratio = flag
                        ? vec.x + blockTarget.acceleration().x * factor
                        : vec.x * rotation.horizontalDrag() + (blockTarget.acceleration().x + blockTarget.velocity().x * (1.0 - rotation.horizontalDrag())) * factor;
                double dist = flag
                        ? vec.z + blockTarget.acceleration().z * factor
                        : vec.z * rotation.horizontalDrag() + (blockTarget.acceleration().z + blockTarget.velocity().z * (1.0 - rotation.horizontalDrag())) * factor;
                if (flag) {
                    double coord = Math.hypot(ratio, dist);
                    double amount = blockTarget.velocity().horizontalLength() + 0.03;
                    if (coord > amount) {
                        ratio *= amount / coord;
                        dist *= amount / coord;
                    }
                }

                otherVec = new Vec3d(ratio, offset, dist);
                if (rotation.climbing()) {
                    otherVec = new Vec3d(MathHelper.clamp(ratio, -0.15, 0.15), Math.max(offset, -0.15), MathHelper.clamp(dist, -0.15, 0.15));
                }
            } else {
                otherVec = vec.add(blockTarget.acceleration().multiply(Math.exp(-i / 2.0)));
            }

            if (predicate.test(otherBox)) {
                otherVec = otherVec.multiply(0.25, 0.05, 0.25);
            }

            Vec3d curVec = callback.findVec(otherBox, otherVec);
            if (flag && rotation.stepHeight() > 0.0 && isVecValid(otherVec, curVec)) {
                Vec3d tmpVec = callback.findVec(otherBox, new Vec3d(0.0, rotation.stepHeight(), 0.0));
                Vec3d altVec = callback.findVec(otherBox.offset(tmpVec), new Vec3d(otherVec.x, 0.0, otherVec.z));
                Vec3d subVec = callback.findVec(otherBox.offset(tmpVec).offset(altVec), new Vec3d(0.0, otherVec.y - tmpVec.y, 0.0));
                Vec3d srcVec = tmpVec.add(altVec).add(subVec);
                if (srcVec.horizontalLengthSquared() > curVec.horizontalLengthSquared() + 1.0E-7) {
                    curVec = srcVec;
                }
            }

            flag = otherVec.y < 0.0 && curVec.y > otherVec.y + 1.0E-7;
            if (flag) {
                active = false;
            }

            otherBox = otherBox.offset(curVec);
            list.add(otherBox);
            vec = new Vec3d(
                    Math.abs(curVec.x - otherVec.x) > 1.0E-7 ? 0.0 : otherVec.x,
                    Math.abs(curVec.y - otherVec.y) > 1.0E-7 ? 0.0 : otherVec.y,
                    Math.abs(curVec.z - otherVec.z) > 1.0E-7 ? 0.0 : otherVec.z);
        }

        return list;
    }

    public static Vec3d findVec(Vec3d vec, float yaw, float pitch, double gravity) {
        Vec3d otherVec = Vec3d.fromPolar(pitch, yaw);
        double scale = otherVec.horizontalLength();
        double offset = vec.horizontalLength();
        double factor = Math.toRadians(pitch);
        double ratio = Math.pow(Math.cos(factor), 2.0);
        Vec3d nextVec = vec.add(0.0, gravity * (-1.0 + ratio * 0.75), 0.0);
        if (nextVec.y < 0.0 && scale > 1.0E-8) {
            double dist = -nextVec.y * 0.1 * ratio;
            nextVec = nextVec.add(otherVec.x * dist / scale, dist, otherVec.z * dist / scale);
        }

        if (pitch < 0.0F && scale > 1.0E-8) {
            double coord = offset * -Math.sin(factor) * 0.04;
            nextVec = nextVec.add(-otherVec.x * coord / scale, coord * 3.2, -otherVec.z * coord / scale);
        }

        if (scale > 1.0E-8) {
            nextVec = nextVec.add((otherVec.x / scale * offset - nextVec.x) * 0.1, 0.0, (otherVec.z / scale * offset - nextVec.z) * 0.1);
        }

        return nextVec.multiply(0.99F, 0.98F, 0.99F);
    }

    private static boolean isVecValid(Vec3d vec, Vec3d otherVec) {
        return Math.abs(vec.x - otherVec.x) > 1.0E-7 || Math.abs(vec.z - otherVec.z) > 1.0E-7;
    }
}
