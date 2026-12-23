package realclient.utils.world;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import java.util.function.Predicate;
import net.minecraft.block.BlockState;
import net.minecraft.fluid.FluidState;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.BlockView;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import realclient.utils.rotation.RotationAngle;

/** Блочный рейкаст из произвольной точки по произвольному углу (порт RaycastUtil из zenith). */
@Environment(EnvType.CLIENT)
public final class ZRaycast {
    private ZRaycast() {
    }

    public static BlockHitResult raycastBlocks(Vec3d start, double distance, RotationAngle angle, boolean fluids) {
        MinecraftClient mc = MinecraftClient.getInstance();
        Entity camera = mc.getCameraEntity();
        if (camera == null || mc.world == null) {
            return null;
        }
        Vec3d v = angle.toVector();
        Vec3d end = start.add(v.x * distance, v.y * distance, v.z * distance);
        return mc.world.raycast(new RaycastContext(start, end, RaycastContext.ShapeType.OUTLINE,
                fluids ? RaycastContext.FluidHandling.ANY : RaycastContext.FluidHandling.NONE, camera));
    }

    /** Рейкаст, который пропускает блоки, не прошедшие фильтр (как RaycastUtil.toVector в zenith). */
    public static BlockHitResult raycastFiltered(Vec3d start, RotationAngle angle, double distance, Predicate<BlockHitResult> filter) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.world == null || mc.player == null) {
            return null;
        }
        Vec3d v = angle.toVector();
        Vec3d end = start.add(v.x * distance, v.y * distance, v.z * distance);
        RaycastContext context = new RaycastContext(start, end, RaycastContext.ShapeType.OUTLINE, RaycastContext.FluidHandling.NONE, mc.player);
        return BlockView.raycast(context.getStart(), context.getEnd(), context, (ctx, pos) -> {
            BlockState state = mc.world.getBlockState(pos);
            FluidState fluid = mc.world.getFluidState(pos);
            Vec3d from = ctx.getStart();
            Vec3d to = ctx.getEnd();
            VoxelShape blockShape = ctx.getBlockShape(state, mc.world, pos);
            BlockHitResult blockHit = mc.world.raycastBlock(from, to, pos, blockShape, state);
            VoxelShape fluidShape = ctx.getFluidShape(fluid, mc.world, pos);
            BlockHitResult fluidHit = fluidShape.raycast(from, to, pos);
            double blockDist = blockHit == null ? Double.MAX_VALUE : from.squaredDistanceTo(blockHit.getPos());
            double fluidDist = fluidHit == null ? Double.MAX_VALUE : from.squaredDistanceTo(fluidHit.getPos());
            BlockHitResult best = blockDist <= fluidDist ? blockHit : fluidHit;
            return filter.test(best) ? best : null;
        }, ctx -> {
            Vec3d diff = ctx.getStart().subtract(ctx.getEnd());
            return BlockHitResult.createMissed(ctx.getEnd(), Direction.getFacing(diff.x, diff.y, diff.z), BlockPos.ofFloored(ctx.getEnd()));
        });
    }
}
