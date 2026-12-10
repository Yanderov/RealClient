package vesence.mixin;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.network.ClientPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Последние отправленные серверу углы и счётчик позиции игрока (Phobia LocalPlayerPositionAccessor). */
@Environment(EnvType.CLIENT)
@Mixin(ClientPlayerEntity.class)
public interface LocalPlayerPositionAccessor {

    @Accessor("lastYawClient")
    float phobia$getLastSentYaw();

    @Accessor("lastPitchClient")
    float phobia$getLastSentPitch();

    @Accessor("ticksSinceLastPositionPacketSent")
    void phobia$setPositionReminder(int ticks);
}
