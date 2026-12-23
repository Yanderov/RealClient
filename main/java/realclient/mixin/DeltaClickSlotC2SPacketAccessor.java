package realclient.mixin;

import net.minecraft.network.packet.c2s.play.ClickSlotC2SPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ClickSlotC2SPacket.class)
public interface DeltaClickSlotC2SPacketAccessor {
    @Accessor("syncId") int delta$getSyncId();
    @Accessor("slot") short delta$getSlot();
    @Mutable @Accessor("slot") void delta$setSlot(short slot);
}
