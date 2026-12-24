package realclient.module.impl.combat;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

/**
 * Yarn port of Dimasik's AutoTrapState (velocity smoothing + box prediction).
 * Entity.smooth velocity estimate matches the source blending exactly
 * (delta vs. last server pos blended 0.75/0.25, gated at 1e-5 / 16.0 lengthsqr).
 */
@Environment(EnvType.CLIENT)
public final class AutoTrapState {
    private static final MinecraftClient mc = MinecraftClient.getInstance();
    private static final Map<UUID, TimingEntry> MAP = new HashMap<>();
    private static ClientWorld level;

    private AutoTrapState() {
    }

    private record TimingEntry(int tick, int serverTick, Vec3d server, Vec3d velocity) {
    }

    public record TimingListEntry(int tick, Box box, boolean grounded) {
    }

    @FunctionalInterface
    public interface CollisionCallback {
        Vec3d resolveVec(Box box, Vec3d vec);
    }

    /** AutoMaceTargetState.computeTimingEntryList (verbatim algorithm). */
    public static List<TimingListEntry> computeTimingEntryList(Box box, Vec3d vec, boolean grounded, double gravity, int count, CollisionCallback callback, Predicate<Box> inWeb) {
        ArrayList<TimingListEntry> list = new ArrayList<>();
        list.add(new TimingListEntry(0, box, grounded));
        for (int i = 1; i <= MathHelper.clamp(count, 0, 12); i++) {
            boolean active = inWeb.test(box);
            Vec3d otherVec = vec;
            if (grounded && otherVec.y <= 0.0) {
                otherVec = new Vec3d(otherVec.x, -0.08, otherVec.z);
            }
            if (active) {
                otherVec = otherVec.multiply(0.25, 0.05, 0.25);
            }
            Vec3d nextVec = callback.resolveVec(box, otherVec);
            grounded = otherVec.y < 0.0 && Math.abs(nextVec.y - otherVec.y) > 1.0E-7;
            box = box.offset(nextVec);
            list.add(new TimingListEntry(i, box, grounded));
            double delta = Math.abs(nextVec.x - otherVec.x) > 1.0E-7 ? 0.0 : otherVec.x;
            double alpha = Math.abs(nextVec.z - otherVec.z) > 1.0E-7 ? 0.0 : otherVec.z;
            double scale = Math.abs(nextVec.y - otherVec.y) > 1.0E-7 ? 0.0 : otherVec.y;
            vec = new Vec3d(delta * (grounded ? 1.0 : 0.98), grounded ? 0.0 : (scale - gravity) * 0.98, alpha * (grounded ? 1.0 : 0.98));
        }
        return list;
    }

    private static Vec3d clearVec(PlayerEntity player) {
        if (level != mc.world) {
            MAP.clear();
            level = mc.world;
        }
        if (MAP.size() > 128) {
            MAP.clear();
        }
        int count = mc.player == null ? player.age : mc.player.age;
        Vec3d vec = player.getEntityPos();
        TimingEntry cached = MAP.get(player.getUuid());
        if (cached != null && cached.tick == count) {
            return cached.velocity;
        }
        Vec3d otherVec = new Vec3d(player.getX() - player.lastX, player.getY() - player.lastY, player.getZ() - player.lastZ);
        Vec3d nextVec = player.getVelocity();
        Vec3d prevVec = nextVec.lengthSquared() > 1.0E-5 ? nextVec : otherVec;
        int index = count;
        if (cached != null && count > cached.tick && count - cached.tick <= 5) {
            if (vec.squaredDistanceTo(cached.server) > 1.0E-6) {
                int size = Math.max(1, count - cached.serverTick);
                Vec3d curVec = vec.subtract(cached.server).multiply(1.0 / size);
                if (curVec.lengthSquared() <= 16.0) {
                    prevVec = new Vec3d(curVec.x * 0.75 + cached.velocity.x * 0.25, curVec.y, curVec.z * 0.75 + cached.velocity.z * 0.25);
                }
            } else {
                index = cached.serverTick;
                if (count - index <= 2) {
                    prevVec = cached.velocity;
                }
            }
        }
        if (!Double.isFinite(prevVec.lengthSquared()) || prevVec.lengthSquared() > 16.0) {
            prevVec = Vec3d.ZERO;
        }
        MAP.put(player.getUuid(), new TimingEntry(count, index, vec, prevVec));
        return prevVec;
    }

    public static List<TimingListEntry> computeTimingEntryList(PlayerEntity player, int count) {
        return mc.world == null
                ? List.of(new TimingListEntry(0, player.getBoundingBox(), player.isOnGround()))
                : computeTimingEntryList(
                        player.getBoundingBox(),
                        clearVec(player),
                        player.isOnGround(),
                        player.hasNoGravity() ? 0.0 : player.getFinalGravity(),
                        count,
                        (box, vec) -> Entity.adjustMovementForCollisions(player, vec, box, mc.world, List.of()),
                        AutoTrapState::isBoxValid);
    }

    public static Box resolveBounds(PlayerEntity player, int count) {
        return player == null ? null : computeTimingEntryList(player, count).getLast().box();
    }

    public static boolean isBoxValid(Box box) {
        if (mc.world == null || box == null) {
            return false;
        }
        for (BlockPos pos : BlockPos.iterate(
                new BlockPos(
                        MathHelper.floor(box.minX + 1.0E-5),
                        MathHelper.floor(box.minY + 1.0E-5),
                        MathHelper.floor(box.minZ + 1.0E-5)),
                new BlockPos(
                        MathHelper.floor(box.maxX - 1.0E-5),
                        MathHelper.floor(box.maxY - 1.0E-5),
                        MathHelper.floor(box.maxZ - 1.0E-5)))) {
            if (mc.world.getBlockState(pos).isOf(Blocks.COBWEB)) {
                return true;
            }
        }
        return false;
    }

    public static boolean isPlayerValid(PlayerEntity player) {
        return player != null && isBoxValid(player.getBoundingBox());
    }
}
