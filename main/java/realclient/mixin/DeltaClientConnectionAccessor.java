package realclient.mixin;

import io.netty.channel.ChannelFutureListener;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.packet.Packet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Direct port of Delta's ClientConnectionAccessor. */
@Environment(EnvType.CLIENT)
@Mixin(ClientConnection.class)
public interface DeltaClientConnectionAccessor {
    @Invoker("sendImmediately")
    void delta$sendWithoutEvent(Packet<?> packet, ChannelFutureListener callbacks, boolean flush);
}
