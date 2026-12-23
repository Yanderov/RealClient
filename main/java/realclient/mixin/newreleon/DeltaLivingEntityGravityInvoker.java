package realclient.mixin.newreleon;

import net.minecraft.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(LivingEntity.class)
public interface DeltaLivingEntityGravityInvoker {
    @Invoker("getGravity")
    double deltaCrit$invokeGetGravity();
}
