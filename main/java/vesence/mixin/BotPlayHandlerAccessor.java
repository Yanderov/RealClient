package vesence.mixin;

import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.client.world.ClientChunkLoadProgress;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(ClientPlayNetworkHandler.class)
public interface BotPlayHandlerAccessor {
    @Accessor("chunkLoadProgress")
    ClientChunkLoadProgress vesence$getChunkLoadProgress();

    @Accessor("chunkLoadProgress")
    void vesence$setChunkLoadProgress(ClientChunkLoadProgress progress);

    @Invoker("setPlayerLoaded")
    void vesence$setPlayerLoaded();
}
