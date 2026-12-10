package vesence.mixin;

import net.minecraft.network.ClientConnection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import vesence.bots.BotConnectionHolder;
import vesence.bots.BotSession;

@Mixin(ClientConnection.class)
public class BotConnectionMixin implements BotConnectionHolder {
    @Unique
    private volatile BotSession vesence$botSession;

    @Override
    public BotSession vesence$bot() {
        return this.vesence$botSession;
    }

    @Override
    public void vesence$setBot(BotSession session) {
        this.vesence$botSession = session;
    }
}
