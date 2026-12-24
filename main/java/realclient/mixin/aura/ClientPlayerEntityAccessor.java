package realclient.mixin.aura;

import net.minecraft.client.network.ClientPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ClientPlayerEntity.class)
public interface ClientPlayerEntityAccessor {
    @Accessor("lastSprinting")
    boolean crit$getLastSprinting();

    @Accessor("lastSprinting")
    void crit$setLastSprinting(boolean sprinting);
}
