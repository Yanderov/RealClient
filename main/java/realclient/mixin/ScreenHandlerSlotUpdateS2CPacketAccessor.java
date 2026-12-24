package realclient.mixin;

import net.minecraft.network.packet.s2c.play.ScreenHandlerSlotUpdateS2CPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ScreenHandlerSlotUpdateS2CPacket.class)
public interface ScreenHandlerSlotUpdateS2CPacketAccessor {
    @Mutable @Accessor("slot") void delta$setSlot(int slot);
}
