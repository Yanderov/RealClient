package realclient.mixin;

import net.minecraft.client.network.ClientLoginNetworkHandler;
import net.minecraft.network.ClientConnection;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import realclient.bots.BotAware;
import realclient.bots.BotConnectionHolder;
import realclient.bots.BotSession;

@Mixin(ClientLoginNetworkHandler.class)
public class BotLoginHandlerMixin implements BotAware {
    @Shadow
    @Final
    private ClientConnection connection;

    @Override
    public BotSession realclient$bot() {
        return ((BotConnectionHolder) this.connection).realclient$bot();
    }
}
