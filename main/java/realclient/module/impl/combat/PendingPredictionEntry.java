package realclient.module.impl.combat;

import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShape;

/** Verbatim Yarn port of dimasik PendingPredictionEntry. */
public final class PendingPredictionEntry {
    private static final double[][] DOUBLES_ARRAY = new double[][]{{0.5, 0.5}, {0.25, 0.5}, {0.75, 0.5}, {0.5, 0.25}, {0.5, 0.75}};

    private PendingPredictionEntry() {
    }

    public static NeighborEntry computeNeighborEntry(VoxelShape voxelShape, BlockPos pos, Direction direction, Vec3d vec, double value, double delta) {
        if (voxelShape.isEmpty()) {
            return null;
        }

        Box box = voxelShape.getBoundingBox().offset(pos);
        if (box.contains(vec)) {
            Vec3d otherVec = vec.add(-direction.getVector().getX() * 0.1, -direction.getVector().getY() * 0.1, -direction.getVector().getZ() * 0.1);
            BlockHitResult hit = voxelShape.raycast(vec, otherVec, pos);
            if (hit != null
                && hit.getType() == HitResult.Type.BLOCK
                && hit.isInsideBlock()
                && hit.getSide() == direction
                && hit.getPos().y > delta
                && vec.squaredDistanceTo(hit.getPos()) <= value * value) {
                return new NeighborEntry(pos.toImmutable(), direction, hit.getPos(), true);
            }
        }
        boolean flag = switch (direction) {
            case UP -> vec.y >= box.maxY - 1.0E-7;
            case DOWN -> vec.y <= box.minY + 1.0E-7;
            case EAST -> vec.x >= box.maxX - 1.0E-7;
            case WEST -> vec.x <= box.minX + 1.0E-7;
            case SOUTH -> vec.z >= box.maxZ - 1.0E-7;
            case NORTH -> vec.z <= box.minZ + 1.0E-7;
        };
        if (!box.contains(vec) && !flag) {
            return null;
        }

        for (Box otherBox : voxelShape.getBoundingBoxes()) {
            Box nextBox = otherBox.offset(pos);

            for (double[] doubles : DOUBLES_ARRAY) {
                Vec3d nextVec = switch (direction) {
                    case UP -> new Vec3d(MathHelper.lerp(doubles[0], nextBox.minX, nextBox.maxX), nextBox.maxY, MathHelper.lerp(doubles[1], nextBox.minZ, nextBox.maxZ));
                    case DOWN -> new Vec3d(MathHelper.lerp(doubles[0], nextBox.minX, nextBox.maxX), nextBox.minY, MathHelper.lerp(doubles[1], nextBox.minZ, nextBox.maxZ));
                    case EAST -> new Vec3d(nextBox.maxX, MathHelper.lerp(doubles[1], nextBox.minY, nextBox.maxY), MathHelper.lerp(doubles[0], nextBox.minZ, nextBox.maxZ));
                    case WEST -> new Vec3d(nextBox.minX, MathHelper.lerp(doubles[1], nextBox.minY, nextBox.maxY), MathHelper.lerp(doubles[0], nextBox.minZ, nextBox.maxZ));
                    case SOUTH -> new Vec3d(MathHelper.lerp(doubles[0], nextBox.minX, nextBox.maxX), MathHelper.lerp(doubles[1], nextBox.minY, nextBox.maxY), nextBox.maxZ);
                    case NORTH -> new Vec3d(MathHelper.lerp(doubles[0], nextBox.minX, nextBox.maxX), MathHelper.lerp(doubles[1], nextBox.minY, nextBox.maxY), nextBox.minZ);
                };
                Vec3d prevVec = nextVec.subtract(vec);
                if (!(nextVec.y <= delta) && !(prevVec.lengthSquared() < 1.0E-10) && !(prevVec.lengthSquared() > value * value)) {
                    BlockHitResult otherHit = voxelShape.raycast(vec, nextVec.add(prevVec.normalize().multiply(0.001)), pos);
                    if (otherHit != null
                        && otherHit.getType() == HitResult.Type.BLOCK
                        && otherHit.getSide() == direction
                        && !(vec.squaredDistanceTo(otherHit.getPos()) > value * value)
                        && (otherHit.isInsideBlock() || !(otherHit.getPos().squaredDistanceTo(nextVec) > 1.0E-6))) {
                        return new NeighborEntry(pos.toImmutable(), direction, otherHit.getPos(), otherHit.isInsideBlock());
                    }
                }
            }
        }

        return null;
    }

    public static NeighborEntry computeNeighborEntry(VoxelShape voxelShape, BlockPos pos, Direction direction, Vec3d vec, double value) {
        return computeNeighborEntry(voxelShape, pos, direction, vec, value, Double.NEGATIVE_INFINITY);
    }
}
