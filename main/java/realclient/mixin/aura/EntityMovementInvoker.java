package realclient.mixin.aura;

import net.minecraft.entity.Entity;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Entity.class)
public interface EntityMovementInvoker {
    @Invoker("adjustMovementForCollisions")
    Vec3d crit$invokeAdjustMovementForCollisions(Vec3d movement);
}
