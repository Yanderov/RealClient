package realclient.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.network.PacketApplyBatcher;
import net.minecraft.network.packet.s2c.play.OverlayMessageS2CPacket;
import net.minecraft.network.packet.s2c.play.PlayerListHeaderS2CPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import realclient.bots.BotAware;
import realclient.bots.BotContext;
import realclient.bots.BotSession;

/** A background session's packets must not touch the HUD or reload the world on screen. */
@Mixin(value = ClientPlayNetworkHandler.class, priority = 900)
public class BotPlayHandlerMixin {
    private static final String FORCE_MAIN_THREAD = "Lnet/minecraft/network/NetworkThreadUtils;forceMainThread("
            + "Lnet/minecraft/network/packet/Packet;Lnet/minecraft/network/listener/PacketListener;"
            + "Lnet/minecraft/network/PacketApplyBatcher;)V";

    @WrapOperation(method = "*", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/MinecraftClient;getPacketApplyBatcher()Lnet/minecraft/network/PacketApplyBatcher;"))
    private PacketApplyBatcher realclient$botBatcher(MinecraftClient instance, Operation<PacketApplyBatcher> original) {
        BotSession session = ((BotAware) this).realclient$bot();
        return session != null && session.batcher() != null ? session.batcher() : original.call(instance);
    }

    @WrapOperation(method = "onEnterReconfiguration", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/MinecraftClient;enterReconfiguration(Lnet/minecraft/client/gui/screen/Screen;)V"))
    private void realclient$botReconfigure(MinecraftClient client, Screen screen, Operation<Void> original) {
        if (!BotContext.background()) {
            original.call(client, screen);
            return;
        }
        ((ClientPlayNetworkHandler) (Object) this).clearWorld();
        client.world = null;
        client.player = null;
        client.interactionManager = null;
    }

    @Inject(method = "onOverlayMessage", at = @At(value = "INVOKE", target = FORCE_MAIN_THREAD,
            shift = At.Shift.AFTER), cancellable = true)
    private void realclient$botActionBar(OverlayMessageS2CPacket packet, CallbackInfo ci) {
        if (BotContext.background()) {
            BotContext.current().setActionBar(packet.text().getString());
            ci.cancel();
        }
    }

    @Inject(method = "onPlayerListHeader", at = @At(value = "INVOKE", target = FORCE_MAIN_THREAD,
            shift = At.Shift.AFTER), cancellable = true)
    private void realclient$botTabHeader(PlayerListHeaderS2CPacket packet, CallbackInfo ci) {
        if (BotContext.background()) {
            BotContext.current().setTabHeader(packet.header());
            ci.cancel();
        }
    }

    @Inject(method = {"onTitle", "onSubtitle", "onTitleFade", "onTitleClear", "onBossBar"},
            at = @At(value = "INVOKE", target = FORCE_MAIN_THREAD, shift = At.Shift.AFTER), cancellable = true)
    private void realclient$botHud(CallbackInfo ci) {
        if (BotContext.background()) ci.cancel();
    }
}
