package realclient.zenith;

import java.util.Objects;
import java.util.Optional;
import java.util.function.Predicate;
import lombok.Generated;
import net.minecraft.block.BlockState;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.projectile.ProjectileUtil;
import net.minecraft.fluid.FluidState;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.hit.HitResult.Type;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.BlockView;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.RaycastContext.FluidHandling;
import net.minecraft.world.RaycastContext.ShapeType;
import org.jetbrains.annotations.Nullable;

public final class RaycastUtil implements ClientAccess {
    public static BlockHitResult getCameraPosVec(double value, RotationAngle rotationAngle, boolean flag) {
        return getCameraEntity2(Objects.requireNonNull(mc.player).getCameraPosVec(1.0F), value, rotationAngle, flag);
    }

    public static BlockHitResult getCameraEntity2(Vec3d start, double value, RotationAngle lookAt, boolean flag) {
        Entity cameraEntity = mc.getCameraEntity();
        if (cameraEntity == null) {
            return null;
        } else {
            Vec3d vector = lookAt.toVector();
            Vec3d end = start.add(vector.x * value, vector.y * value, vector.z * value);
            ClientWorld world = mc.world;
            if (world == null) {
                return null;
            } else {
                FluidHandling fluidHandling = flag ? FluidHandling.ANY : FluidHandling.NONE;
                RaycastContext context = new RaycastContext(start, end, ShapeType.OUTLINE, fluidHandling, cameraEntity);
                return world.raycast(context);
            }
        }
    }

    public static HitResult getCameraPosVec2(double value, RotationAngle rotationAngle, float tickProgress, boolean flag) {
        Vec3d cameraPosVec = mc.getCameraEntity().getCameraPosVec(tickProgress);
        Vec3d vector = rotationAngle.toVector();
        Vec3d end = cameraPosVec.add(vector.x * value, vector.y * value, vector.z * value);
        return mc.world.raycast(new RaycastContext(cameraPosVec, end, ShapeType.OUTLINE, flag ? FluidHandling.ANY : FluidHandling.NONE, mc.getCameraEntity()));
    }

    public static BlockHitResult computeHitResult2(Vec3d start, Vec3d end, ShapeType shapeType) {
        return raycast(start, end, shapeType, mc.player);
    }

    public static BlockHitResult raycast(Vec3d start, Vec3d end, ShapeType shapeType, Entity entity) {
        return mc.world.raycast(new RaycastContext(start, end, shapeType, FluidHandling.NONE, entity));
    }

    public static boolean isValidValue(double value, RotationAngle lookFromEyes, LivingEntity entity) {
        return getCameraEntity(value, lookFromEyes, entity2 -> entity2 == entity) != null;
    }

    public static EntityHitResult getCameraEntity(double value, RotationAngle rotation, Predicate<Entity> entityFilter) {
        Entity cameraEntity = mc.getCameraEntity();
        if (cameraEntity == null) {
            return null;
        } else {
            Vec3d cameraPosVec = cameraEntity.getCameraPosVec(1.0F);
            Vec3d vector = rotation.toVector();
            Vec3d max = cameraPosVec.add(vector.x * value, vector.y * value, vector.z * value);
            Box expand = cameraEntity.getBoundingBox().stretch(vector.multiply(value)).expand(1.0, 1.0, 1.0);
            return ProjectileUtil.raycast(cameraEntity, cameraPosVec, max, expand, entity -> !entity.isSpectator() && entityFilter.test(entity), value * value);
        }
    }

    public static EntityHitResult getCameraEntity3(RotationAngle rotationAngle, Predicate<Entity> entityFilter) {
        Entity cameraEntity = mc.getCameraEntity();
        if (cameraEntity != null && mc.world != null) {
            Vec3d cameraPosVec = cameraEntity.getCameraPosVec(1.0F);
            Vec3d vector = rotationAngle.toVector();
            Entity entity = null;
            Vec3d pos = null;
            double maxValue = Double.MAX_VALUE;

            for (Entity entity2 : mc.world.getEntities()) {
                if (entity2 != cameraEntity && !entity2.isSpectator() && entityFilter.test(entity2)) {
                    Box expand = entity2.getBoundingBox().expand(entity2.getTargetingMargin());
                    Vec3d vec;
                    if (expand.contains(cameraPosVec)) {
                        vec = cameraPosVec;
                    } else {
                        double value = cameraPosVec.distanceTo(expand.getCenter()) + expand.getLengthX() + expand.getLengthY() + expand.getLengthZ();
                        java.util.Optional<net.minecraft.util.math.Vec3d> raycast = expand.raycast(cameraPosVec, cameraPosVec.add(vector.multiply(value)));
                        if (raycast.isEmpty()) {
                            continue;
                        }

                        vec = (Vec3d)raycast.get();
                    }

                    double squaredDistanceTo = cameraPosVec.squaredDistanceTo(vec);
                    if (squaredDistanceTo < maxValue) {
                        entity = entity2;
                        pos = vec;
                        maxValue = squaredDistanceTo;
                    }
                }
            }

            return entity == null ? null : new EntityHitResult(entity, pos);
        } else {
            return null;
        }
    }

    /** When true, thin blocks (stairs, grass, trapdoors, doors, webs...) do not stop attack/look rays (Aura "wallbypass"). */
    public static volatile boolean ignoreThinBlocks = true;

    public static boolean isValidHitResult(BlockHitResult hitResult) {
        if (hitResult != null && ignoreThinBlocks) {
            net.minecraft.block.BlockState blockState = mc.world.getBlockState(hitResult.getBlockPos());
            net.minecraft.block.Block block = blockState.getBlock();
            return !(block instanceof net.minecraft.block.StairsBlock)
                && block != net.minecraft.block.Blocks.KELP
                && block != net.minecraft.block.Blocks.KELP_PLANT
                && block != net.minecraft.block.Blocks.TALL_SEAGRASS
                && block != net.minecraft.block.Blocks.TALL_GRASS
                && !(block instanceof net.minecraft.block.GrassBlock)
                && !(block instanceof net.minecraft.block.TrapdoorBlock)
                && block != net.minecraft.block.Blocks.COBWEB
                && !(block instanceof net.minecraft.block.DoorBlock);
        }
        return true;
    }

    public static boolean isInRange(RotationAngle rotation, Vec3d vec, Box boundingBox, double radius, boolean flag) {
        double max = Math.max(mc.player.getBlockInteractionRange(), radius);
        double square = MathHelper.square(max);
        BlockHitResult vector = toVector(vec, rotation, max, RaycastUtil::isValidHitResult);
        double squaredDistanceTo = vector.getPos().squaredDistanceTo(vec);
        if (flag && vector.getType() != Type.MISS) {
            square = squaredDistanceTo;
            max = Math.sqrt(squaredDistanceTo);
        }

        Vec3d vector2 = rotation.toVector();
        Vec3d to = vec.add(vector2.x * max, vector2.y * max, vector2.z * max);
        Vec3d vec2 = computeVec(vec, to, boundingBox, square);
        return vec2 != null && (vec2.squaredDistanceTo(vec) < squaredDistanceTo || !flag) && vec2.isInRange(vec, radius);
    }

    public static HitResult toVector2(Vec3d start, RotationAngle rotationAngle, double value) {
        Vec3d vector = rotationAngle.toVector();
        Vec3d end = start.add(vector.x * value, vector.y * value, vector.z * value);
        return mc.world.raycast(new RaycastContext(start, end, ShapeType.OUTLINE, FluidHandling.NONE, mc.player));
    }

    @Nullable
    public static Vec3d computeVec(Vec3d from, Vec3d to, Box box, double square) {
        Vec3d vec = null;
        java.util.Optional<net.minecraft.util.math.Vec3d> raycast = box.raycast(from, to);
        if (box.contains(from)) {
            if (square >= 0.0) {
                vec = raycast.orElse(from);
            }
        } else if (raycast.isPresent()) {
            Vec3d vec2 = (Vec3d)raycast.get();
            double squaredDistanceTo = from.squaredDistanceTo(vec2);
            if (squaredDistanceTo < square || square == 0.0) {
                vec = vec2;
            }
        }

        return vec;
    }

    private static HitResult ensureTargetInRange(HitResult hitResult, Vec3d pos, double radius) {
        Vec3d vec = hitResult.getPos();
        if (!vec.isInRange(pos, radius)) {
            Vec3d pos2 = hitResult.getPos();
            Direction facing = Direction.getFacing(pos2.x - pos.x, pos2.y - pos.y, pos2.z - pos.z);
            return BlockHitResult.createMissed(pos2, facing, BlockPos.ofFloored(pos2));
        } else {
            return hitResult;
        }
    }

    public static boolean isPresent(Vec3d vec, double value, Box box) {
        Vec3d eyePos = Objects.requireNonNull(mc.player).getEyePos();
        return box.contains(eyePos) || box.raycast(eyePos, eyePos.add(vec.multiply(value))).isPresent();
    }

    public static BlockHitResult toVector(Vec3d start, RotationAngle rotation, double blockInteractionRange, Predicate<BlockHitResult> hitResultFilter) {
        Vec3d vector = rotation.toVector();
        Vec3d end = start.add(vector.x * blockInteractionRange, vector.y * blockInteractionRange, vector.z * blockInteractionRange);
        return computeHitResult(new RaycastContext(start, end, ShapeType.OUTLINE, FluidHandling.NONE, mc.player), hitResultFilter);
    }

    public static BlockHitResult computeHitResult(RaycastContext context, Predicate<BlockHitResult> hitResultFilter) {
        return BlockView.raycast(context.getStart(), context.getEnd(), context, (raycastContext, pos) -> {
            BlockState blockState = mc.world.getBlockState(pos);
            FluidState fluidState = mc.world.getFluidState(pos);
            Vec3d start = raycastContext.getStart();
            Vec3d end = raycastContext.getEnd();
            VoxelShape blockShape = raycastContext.getBlockShape(blockState, mc.world, pos);
            BlockHitResult raycastBlock = mc.world.raycastBlock(start, end, pos, blockShape, blockState);
            VoxelShape fluidShape = raycastContext.getFluidShape(fluidState, mc.world, pos);
            BlockHitResult raycast = fluidShape.raycast(start, end, pos);
            double distanceSq = raycastBlock == null ? Double.MAX_VALUE : raycastContext.getStart().squaredDistanceTo(raycastBlock.getPos());
            double value = raycast == null ? Double.MAX_VALUE : raycastContext.getStart().squaredDistanceTo(raycast.getPos());
            if (!hitResultFilter.test(distanceSq <= value ? raycastBlock : raycast)) {
                return null;
            } else {
                return distanceSq <= value ? raycastBlock : raycast;
            }
        }, raycastContext2 -> {
            Vec3d vec = raycastContext2.getStart().subtract(raycastContext2.getEnd());
            return BlockHitResult.createMissed(raycastContext2.getEnd(), Direction.getFacing(vec.x, vec.y, vec.z), BlockPos.ofFloored(raycastContext2.getEnd()));
        });
    }

    public static BlockHitResult raycast2(Vec3d start, Vec3d end, BlockPos pos, VoxelShape voxelShape, BlockState state) {
        BlockHitResult raycast = voxelShape.raycast(start, end, pos);
        if (raycast != null) {
            BlockHitResult hitResult = state.getRaycastShape(mc.world, pos).raycast(start, end, pos);
            if (hitResult != null && hitResult.getPos().subtract(start).lengthSquared() < raycast.getPos().subtract(start).lengthSquared()) {
                return raycast.withSide(hitResult.getSide());
            }
        }

        return raycast;
    }

    @Generated
    private RaycastUtil() {
        throw new UnsupportedOperationException("This is a utility class and cannot be instantiated");
    }
}
