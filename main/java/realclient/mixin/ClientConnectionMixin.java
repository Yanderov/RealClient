package realclient.mixin;

import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelOutboundHandlerAdapter;
import io.netty.channel.ChannelPipeline;
import io.netty.channel.ChannelPromise;
import io.netty.handler.proxy.ProxyConnectException;
import io.netty.handler.proxy.ProxyHandler;
import java.net.SocketAddress;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.NetworkSide;
import net.minecraft.network.handler.PacketSizeLogger;
import net.minecraft.network.listener.PacketListener;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.play.CloseHandledScreenC2SPacket;
import net.minecraft.client.MinecraftClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import realclient.event.EventManager;
import realclient.event.impl.EventPacket;
import realclient.event.impl.EventPacketPostSend;
import realclient.event.player.ScreenCloseEvent;
import ru.zov.implement.features.modules.combat.killaura.util.SlotSyncHandler;
import realclient.utils.network.NetworkUtils;
import realclient.utils.proxy.ProxyConfig;

@Environment(EnvType.CLIENT)
@Mixin({ClientConnection.class})
public class ClientConnectionMixin {

   /** Packets of a session that is not on screen are none of the client modules' business. */
   private boolean realclient$fromBackground() {
      return realclient.bots.BotManager.get().isBackground(((realclient.bots.BotConnectionHolder) this).realclient$bot());
   }

   @Inject(method = "addHandlers", at = @At("HEAD"))
   private static void realclient$installSocksProxy(ChannelPipeline pipeline,
                                                  NetworkSide side, boolean local,
                                                  PacketSizeLogger packetSizeLogger,
                                                  CallbackInfo info) {

      if (local || !ProxyConfig.isEnabled() || pipeline.get("realclient_proxy") != null) return;

      realclient.utils.proxy.ProxyProfile profile = ProxyConfig.currentProfile();
      try {
         String validationError = profile.validationError();
         if (validationError != null) throw new IllegalArgumentException(validationError);

         ProxyHandler handler = profile.createHandler();
         if (handler == null) throw new IllegalArgumentException("Invalid proxy profile");
         pipeline.addFirst("realclient_proxy", handler);
         handler.connectFuture().addListener(future -> {
            if (future.isSuccess()) ProxyConfig.markApplied(profile);
            else ProxyConfig.markFailure(future.cause());
         });
      } catch (Throwable error) {

         ProxyConfig.markFailure(error);
         realclient$installProxyFailure(pipeline, error);
         System.err.println("[RealClient] Proxy connection blocked: " + error.getMessage());
      }
   }

   private static void realclient$installProxyFailure(ChannelPipeline pipeline, Throwable source) {
      if (pipeline.get("realclient_proxy_failure") != null) return;
      String detail = source == null || source.getMessage() == null || source.getMessage().isBlank()
              ? "invalid proxy configuration"
              : source.getMessage();
      pipeline.addFirst("realclient_proxy_failure", new ChannelOutboundHandlerAdapter() {
         @Override
         public void connect(ChannelHandlerContext context, SocketAddress remoteAddress,
                             SocketAddress localAddress, ChannelPromise promise) {
            ProxyConnectException failure = new ProxyConnectException("Proxy connection failed: " + detail);
            promise.tryFailure(failure);
            context.close();
         }
      });
   }

   @Inject(
      method = {"handlePacket"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private static <T extends PacketListener> void handlePacketPre(Packet<T> packet, PacketListener listener, CallbackInfo info) {
      if (packet == null) return;
      if (listener instanceof realclient.bots.BotAware aware
              && realclient.bots.BotManager.get().isBackground(aware.realclient$bot())) return;
      SlotSyncHandler.packet(packet);
      try {
         EventPacket packetEvent = new EventPacket(packet, false);
         EventManager.call(packetEvent);
         if (packetEvent.isCancelled()) {
            info.cancel();
         }
      } catch (Throwable e) {

         System.err.println("[RealClient] Error in handlePacket event (ignored): "
                 + e.getClass().getSimpleName() + ": " + e.getMessage());
      }
   }

   @Inject(
      method = {"send(Lnet/minecraft/network/packet/Packet;)V"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void sendPre(Packet<?> packet, CallbackInfo info) {
      if (packet == null) return;

      if (NetworkUtils.isSending() || realclient$fromBackground()) return;
      try {
         EventPacket packetEvent = new EventPacket(packet, true);
         EventManager.call(packetEvent);
         if (packetEvent.isCancelled()) {
            info.cancel();
         }

         if (packet instanceof CloseHandledScreenC2SPacket closePacket) {
            MinecraftClient mc = MinecraftClient.getInstance();
            ScreenCloseEvent screenCloseEvent = new ScreenCloseEvent(mc.currentScreen, closePacket.getSyncId());
            EventManager.call(screenCloseEvent);
            if (screenCloseEvent.isCancelled()) {
               info.cancel();
            }
         }
      } catch (Throwable e) {

         System.err.println("[RealClient] Error in send event (ignored): "
                 + e.getClass().getSimpleName() + ": " + e.getMessage());
      }
   }

   @Inject(
      method = {"send(Lnet/minecraft/network/packet/Packet;)V"},
      at = {@At("TAIL")}
   )
   private void realclient$observeSentCombatState(Packet<?> packet, CallbackInfo info) {
      if (realclient$fromBackground()) return;
      SlotSyncHandler.packet(packet);
      EventManager.call(new EventPacketPostSend(packet));
   }
}
