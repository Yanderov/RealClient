package realclient.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientCommonNetworkHandler;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.DisconnectionInfo;
import net.minecraft.network.PacketApplyBatcher;
import net.minecraft.network.packet.c2s.common.ResourcePackStatusC2SPacket;
import net.minecraft.network.packet.s2c.common.ResourcePackSendS2CPacket;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import realclient.bots.BotAware;
import realclient.bots.BotConnectionHolder;
import realclient.bots.BotManager;
import realclient.bots.BotSession;

@Mixin(value = ClientCommonNetworkHandler.class, priority = 900)
public abstract class BotCommonHandlerMixin implements BotAware {
    @Shadow
    @Final
    protected MinecraftClient client;
    @Shadow
    @Final
    protected ClientConnection connection;

    @Override
    public BotSession realclient$bot() {
        return ((BotConnectionHolder) this.connection).realclient$bot();
    }

    @WrapOperation(method = "*", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/MinecraftClient;getPacketApplyBatcher()Lnet/minecraft/network/PacketApplyBatcher;"))
    private PacketApplyBatcher realclient$botBatcher(MinecraftClient instance, Operation<PacketApplyBatcher> original) {
        BotSession session = realclient$bot();
        return session != null && session.batcher() != null ? session.batcher() : original.call(instance);
    }

    @Inject(method = "onDisconnected", at = @At("HEAD"), cancellable = true)
    private void realclient$botDisconnected(DisconnectionInfo info, CallbackInfo ci) {
        BotSession session = realclient$bot();
        if (session == null) return;
        BotManager manager = BotManager.get();
        if (session == manager.main()) {
            if (!manager.isForeground(session)) {
                ci.cancel();
                ClientCommonNetworkHandler handler = (ClientCommonNetworkHandler) (Object) this;
                this.client.send(() -> {
                    manager.switchToMain();
                    handler.onDisconnected(info);
                });
            }
            return;
        }
        if (info != null && info.reason() != null) session.setError(info.reason().getString());
        this.client.send(() -> manager.onLost(session));
        ci.cancel();
    }

    @Inject(method = "onResourcePackSend", at = @At("HEAD"), cancellable = true)
    private void realclient$botResourcePack(ResourcePackSendS2CPacket packet, CallbackInfo ci) {
        BotSession session = realclient$bot();
        if (session == null || session == BotManager.get().main()) return;
        this.connection.send(new ResourcePackStatusC2SPacket(packet.id(), ResourcePackStatusC2SPacket.Status.ACCEPTED));
        this.connection.send(new ResourcePackStatusC2SPacket(packet.id(), ResourcePackStatusC2SPacket.Status.DOWNLOADED));
        this.connection.send(new ResourcePackStatusC2SPacket(packet.id(), ResourcePackStatusC2SPacket.Status.SUCCESSFULLY_LOADED));
        ci.cancel();
    }
}
