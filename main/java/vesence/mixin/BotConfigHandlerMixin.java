package vesence.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientConfigurationNetworkHandler;
import net.minecraft.network.PacketApplyBatcher;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import vesence.bots.BotAware;
import vesence.bots.BotSession;

@Mixin(ClientConfigurationNetworkHandler.class)
public class BotConfigHandlerMixin {
    @WrapOperation(method = "*", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/MinecraftClient;getPacketApplyBatcher()Lnet/minecraft/network/PacketApplyBatcher;"))
    private PacketApplyBatcher vesence$botBatcher(MinecraftClient instance, Operation<PacketApplyBatcher> original) {
        BotSession session = ((BotAware) this).vesence$bot();
        return session != null && session.batcher() != null ? session.batcher() : original.call(instance);
    }
}
