package realclient.mixin;

import net.minecraft.network.ClientConnection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import realclient.bots.BotConnectionHolder;
import realclient.bots.BotSession;

@Mixin(ClientConnection.class)
public class BotConnectionMixin implements BotConnectionHolder {
    @Unique
    private volatile BotSession realclient$botSession;

    @Override
    public BotSession realclient$bot() {
        return this.realclient$botSession;
    }

    @Override
    public void realclient$setBot(BotSession session) {
        this.realclient$botSession = session;
    }
}
