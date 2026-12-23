package realclient.mixin;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.network.packet.c2s.play.PlayerInteractEntityC2SPacket;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import realclient.access.IPlayerInteractEntityC2SPacketAccess;

@Environment(EnvType.CLIENT)
@Mixin(PlayerInteractEntityC2SPacket.class)
public abstract class PlayerInteractEntityC2SPacketMixin implements IPlayerInteractEntityC2SPacketAccess {
    @Shadow @Final private int entityId;

    @Override
    public int realclient$getEntityId() {
        return this.entityId;
    }
}
