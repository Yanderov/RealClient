package realclient.mixin.aura;

import net.minecraft.entity.Entity;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.List;

/** 1.21.11 mapping of the two private collision helpers used by donor MaceUtil. */
@Mixin(Entity.class)
public interface EntityCollisionPredictionInvoker {
    @Invoker("findCollisionsForMovement")
    static List<VoxelShape> crit$invokeFindCollisionsForMovement(
            Entity entity, World world, List<VoxelShape> reusable, Box box) {
        throw new AssertionError();
    }

    @Invoker("adjustMovementForCollisions")
    static Vec3d crit$invokeAdjustMovementForCollisions(
            Entity entity, Vec3d movement, Box boundingBox, World world,
            List<VoxelShape> collisions) {
        throw new AssertionError();
    }
}
