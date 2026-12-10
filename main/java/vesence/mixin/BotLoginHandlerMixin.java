package vesence.mixin;

import net.minecraft.client.network.ClientLoginNetworkHandler;
import net.minecraft.network.ClientConnection;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import vesence.bots.BotAware;
import vesence.bots.BotConnectionHolder;
import vesence.bots.BotSession;

@Mixin(ClientLoginNetworkHandler.class)
public class BotLoginHandlerMixin implements BotAware {
    @Shadow
    @Final
    private ClientConnection connection;

    @Override
    public BotSession vesence$bot() {
        return ((BotConnectionHolder) this.connection).vesence$bot();
    }
}
