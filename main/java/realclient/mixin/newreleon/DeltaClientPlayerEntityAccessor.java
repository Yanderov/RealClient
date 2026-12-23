package realclient.mixin.newreleon;

import net.minecraft.client.network.ClientPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ClientPlayerEntity.class)
public interface DeltaClientPlayerEntityAccessor {
    @Accessor("lastSprinting")
    boolean deltaCrit$getLastSprinting();

    @Accessor("lastSprinting")
    void deltaCrit$setLastSprinting(boolean sprinting);
}
