package realclient.utils.world;

import java.util.Comparator;
import java.util.List;
import java.util.Set;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult.Type;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import realclient.utils.rotation.RotationAngle;

public final class MineArea {
    private static final MineArea.MineBounds MINE_BOUNDS = new MineArea.MineBounds(-173, -154, 52, 61, -188, -167);
    private static final MineArea.MineBounds MINE_BOUNDS2 = new MineArea.MineBounds(-147, -127, 51, 62, -161, -141);
    private static final Set<Block> BLOCKS = Set.of(
        Blocks.COAL_ORE,
        Blocks.DEEPSLATE_COAL_ORE,
        Blocks.IRON_ORE,
        Blocks.DEEPSLATE_IRON_ORE,
        Blocks.COPPER_ORE,
        Blocks.DEEPSLATE_COPPER_ORE,
        Blocks.GOLD_ORE,
        Blocks.DEEPSLATE_GOLD_ORE,
        Blocks.REDSTONE_ORE,
        Blocks.DEEPSLATE_REDSTONE_ORE,
        Blocks.EMERALD_ORE,
        Blocks.DEEPSLATE_EMERALD_ORE,
        Blocks.LAPIS_ORE,
        Blocks.DEEPSLATE_LAPIS_ORE,
        Blocks.DIAMOND_ORE,
        Blocks.DEEPSLATE_DIAMOND_ORE,
        Blocks.NETHER_GOLD_ORE,
        Blocks.NETHER_QUARTZ_ORE,
        Blocks.ANCIENT_DEBRIS,
        Blocks.CLAY
    );

    public static MineArea.MineBounds computeMineBounds(boolean isSelected) {
        return isSelected ? MINE_BOUNDS2 : MINE_BOUNDS;
    }

    private MineArea() {
    }

    public static boolean isValidBlock(Block block) {
        return BLOCKS.contains(block);
    }

    public static boolean isValidMineBounds(MineArea.MineBounds mineBounds, BlockPos pos) {
        return pos.getX() >= mineBounds.minX()
            && pos.getX() <= mineBounds.maxX()
            && pos.getY() >= mineBounds.minY()
            && pos.getY() <= mineBounds.maxY()
            && pos.getZ() >= mineBounds.minZ()
            && pos.getZ() <= mineBounds.maxZ();
    }

    public static boolean check(MineArea.MineBounds mineBounds, Vec3d vec) {
        return vec.x >= mineBounds.minX() && vec.x <= mineBounds.maxX() + 1.0 && vec.z >= mineBounds.minZ() && vec.z <= mineBounds.maxZ() + 1.0;
    }

    public static boolean isValidMineBounds2(MineArea.MineBounds mineBounds, BlockPos pos) {
        return pos.getX() >= mineBounds.minX()
            && pos.getX() <= mineBounds.maxX()
            && pos.getY() >= mineBounds.minY() - 3
            && pos.getY() <= mineBounds.maxY() + 3
            && pos.getZ() >= mineBounds.minZ()
            && pos.getZ() <= mineBounds.maxZ();
    }

    public static boolean isChunkLoaded(MineArea.MineBounds mineBounds, World world) {
        int value = mineBounds.minX() - 4;
        int value2 = mineBounds.maxX() + 4;
        int value3 = mineBounds.minZ() - 4;
        int value4 = mineBounds.maxZ() + 4;
        int value5 = (mineBounds.minX() + mineBounds.maxX()) / 2;
        int value6 = (mineBounds.minZ() + mineBounds.maxZ()) / 2;
        return world.isChunkLoaded(new BlockPos(value, mineBounds.minY(), value3))
            && world.isChunkLoaded(new BlockPos(value, mineBounds.minY(), value4))
            && world.isChunkLoaded(new BlockPos(value2, mineBounds.minY(), value3))
            && world.isChunkLoaded(new BlockPos(value2, mineBounds.minY(), value4))
            && world.isChunkLoaded(new BlockPos(value5, mineBounds.minY(), value6));
    }

    public static double squaredDistanceTo(Vec3d eyePos, BlockPos pos) {
        double max = Math.max((double)pos.getX(), Math.min(pos.getX() + 1.0, eyePos.x));
        double y = Math.max((double)pos.getY(), Math.min(pos.getY() + 1.0, eyePos.y));
        double z = Math.max((double)pos.getZ(), Math.min(pos.getZ() + 1.0, eyePos.z));
        return eyePos.squaredDistanceTo(max, y, z);
    }

    public static BlockHitResult computeHitResult(BlockPos pos, double value, Vec3d start) {
        Vec3d centerPos = pos.toCenterPos();
        double x = 0.49;
        Vec3d[] vecs = new Vec3d[]{
            centerPos,
            centerPos.add(x, 0.0, 0.0),
            centerPos.add(-x, 0.0, 0.0),
            centerPos.add(0.0, x, 0.0),
            centerPos.add(0.0, -x, 0.0),
            centerPos.add(0.0, 0.0, x),
            centerPos.add(0.0, 0.0, -x)
        };

        for (Vec3d vec : vecs) {
            BlockHitResult hitResult = ZRaycast.raycastBlocks(start, value, RotationAngle.lookAt(vec, start), false);
            if (hitResult != null && hitResult.getType() != Type.MISS && hitResult.getBlockPos().equals(pos)) {
                return hitResult;
            }
        }

        return null;
    }

    static boolean isValidPos2(BlockPos pos, Vec3d vec, Vec3d vec2, double value) {
        Vec3d vec3 = pos.toCenterPos().subtract(vec);
        double value2 = vec3.x * vec2.x + vec3.z * vec2.z;
        return value2 > 0.0 && value2 <= value + 0.75 && computeValue(pos, vec, vec2) <= 1.2;
    }

    static boolean isValidPos(BlockPos pos, Vec3d vec, Vec3d vec2, double value) {
        Vec3d vec3 = pos.toCenterPos().subtract(vec);
        double value2 = vec3.x * vec2.x + vec3.z * vec2.z;
        return value2 > -0.35 && value2 <= Math.min(value + 0.75, 4.25) && computeValue(pos, vec, vec2) <= 2.25;
    }

    public static BlockPos computePos(BlockPos pos, List<BlockPos> poses, Vec3d vec, Vec3d vec2) {
        Vec3d centerPos = pos.toCenterPos();
        Vec3d vec3 = new Vec3d(centerPos.x - vec2.x, 0.0, centerPos.z - vec2.z);
        double lengthSquared = vec3.lengthSquared();
        if (lengthSquared < 0.01) {
            return null;
        } else {
            double value = Math.sqrt(lengthSquared);
            Vec3d vec4 = vec3.multiply(1.0 / value);
            return poses.stream()
                .filter(pos2 -> !pos2.equals(pos))
                .filter(pos3 -> isValidPos(pos3, vec2, vec4, value))
                .min(Comparator.<BlockPos>comparingDouble(pos4 -> squaredDistanceTo(vec, pos4)).thenComparingDouble(pos5 -> computeValue(pos5, vec2, vec4)))
                .orElse(null);
        }
    }

    public static BlockPos toCenterPos(BlockPos pos, List<BlockPos> poses, Vec3d vec, Vec3d vec2, int value) {
        if (pos.getY() != value) {
            return null;
        } else {
            Vec3d centerPos = pos.toCenterPos();
            Vec3d vec3 = new Vec3d(centerPos.x - vec2.x, 0.0, centerPos.z - vec2.z);
            double lengthSquared = vec3.lengthSquared();
            if (lengthSquared < 0.01) {
                return null;
            } else {
                double value2 = Math.sqrt(lengthSquared);
                Vec3d vec4 = vec3.multiply(1.0 / value2);
                return poses.stream()
                    .filter(pos2 -> pos2.getY() == pos.getY())
                    .filter(pos3 -> isValidPos2(pos3, vec2, vec4, value2))
                    .min(Comparator.<BlockPos>comparingDouble(pos4 -> computeValue(pos4, vec2, vec4)).thenComparingDouble(pos5 -> squaredDistanceTo(vec, pos5)))
                    .orElse(null);
            }
        }
    }

    static double computeValue(BlockPos pos, Vec3d vec, Vec3d vec2) {
        Vec3d vec3 = pos.toCenterPos().subtract(vec);
        double value = vec3.x * vec2.x + vec3.z * vec2.z;
        double value2 = vec.x + vec2.x * value;
        double value3 = vec.z + vec2.z * value;
        double value4 = pos.getX() + 0.5 - value2;
        double value5 = pos.getZ() + 0.5 - value3;
        return value4 * value4 + value5 * value5;
    }

    public record MineBounds(int minX, int maxX, int minY, int maxY, int minZ, int maxZ) {
    }
}
