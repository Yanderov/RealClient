package realclient.mixin.newreleon;

import net.minecraft.entity.Entity;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Entity.class)
public interface DeltaEntityMovementInvoker {
    @Invoker("adjustMovementForCollisions")
    Vec3d deltaCrit$invokeAdjustMovementForCollisions(Vec3d movement);
}
