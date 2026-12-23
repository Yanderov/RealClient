package realclient.utils.projectile;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;

public final class PearlTrajectory {
    public static final double SPEED = 1.5D;
    public static final double GRAVITY = 0.03D;
    public static final double AIR_DRAG = 0.99D;
    public static final double WATER_DRAG = 0.8D;

    private PearlTrajectory() {
    }

    public static Result trace(World world, Vec3d start, Vec3d initialVelocity,
                               Entity raycastContext, int maxTicks) {
        if (world == null || start == null || initialVelocity == null || raycastContext == null) {
            return Result.empty(start);
        }

        List<Vec3d> points = new ArrayList<>(Math.min(maxTicks + 1, 301));
        points.add(start);
        Vec3d position = start;
        Vec3d velocity = initialVelocity;
        BlockPos.Mutable blockPos = new BlockPos.Mutable();

        if (velocity.lengthSquared() < 1.0E-6D) {
            return new Result(points, null);
        }

        for (int tick = 0; tick < maxTicks; tick++) {
            Vec3d next = position.add(velocity);
            BlockHitResult hit = world.raycast(new RaycastContext(
                    position, next, RaycastContext.ShapeType.COLLIDER,
                    RaycastContext.FluidHandling.NONE, raycastContext));
            if (hit.getType() == HitResult.Type.BLOCK) {
                points.add(hit.getPos());
                return new Result(points, hit.getPos());
            }

            points.add(next);
            position = next;
            blockPos.set(MathHelper.floor(position.x), MathHelper.floor(position.y), MathHelper.floor(position.z));
            double drag = world.getBlockState(blockPos).isOf(Blocks.WATER) ? WATER_DRAG : AIR_DRAG;
            velocity = new Vec3d(
                    velocity.x * drag,
                    velocity.y * drag - GRAVITY,
                    velocity.z * drag);
            if (position.y <= world.getBottomY()) break;
        }

        return new Result(points, null);
    }

    public record Result(List<Vec3d> points, Vec3d landing) {
        public Result {
            points = points == null || points.isEmpty()
                    ? List.of()
                    : Collections.unmodifiableList(points);
        }

        public static Result empty(Vec3d start) {
            return new Result(start == null ? List.of() : List.of(start), null);
        }
    }
}
