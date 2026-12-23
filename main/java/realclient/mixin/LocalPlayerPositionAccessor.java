package realclient.mixin;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.network.ClientPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Последние отправленные серверу углы и счётчик позиции игрока (Silent LocalPlayerPositionAccessor). */
@Environment(EnvType.CLIENT)
@Mixin(ClientPlayerEntity.class)
public interface LocalPlayerPositionAccessor {

    @Accessor("lastYawClient")
    float silentrot$getLastSentYaw();

    @Accessor("lastPitchClient")
    float silentrot$getLastSentPitch();

    @Accessor("ticksSinceLastPositionPacketSent")
    void silentrot$setPositionReminder(int ticks);
}
