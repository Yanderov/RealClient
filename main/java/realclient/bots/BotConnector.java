package realclient.bots;

import com.mojang.authlib.GameProfile;
import io.netty.channel.ChannelFuture;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.Address;
import net.minecraft.client.network.AllowedAddressResolver;
import net.minecraft.client.network.ClientLoginNetworkHandler;
import net.minecraft.client.network.ServerAddress;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.client.world.ClientChunkLoadProgress;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.NetworkSide;
import net.minecraft.network.NetworkingBackend;
import net.minecraft.network.packet.c2s.login.LoginHelloC2SPacket;
import net.minecraft.network.state.LoginStates;
import net.minecraft.text.Text;

/** Opens an offline-mode login for a bot session on its own thread. */
final class BotConnector {
    private BotConnector() {
    }

    static void connect(BotSession session, String ip) {
        MinecraftClient mc = MinecraftClient.getInstance();
        boolean nativeTransport = mc.options.shouldUseNativeTransport();
        Thread thread = new Thread(() -> {
            try {
                ServerAddress address = ServerAddress.parse(ip);
                Optional<InetSocketAddress> resolved =
                        AllowedAddressResolver.DEFAULT.resolve(address).map(Address::getInetSocketAddress);
                if (resolved.isEmpty()) {
                    fail(session, "Сервер не найден: " + ip);
                    return;
                }
                ClientConnection connection = new ClientConnection(NetworkSide.CLIENTBOUND);
                ((BotConnectionHolder) connection).realclient$setBot(session);
                ChannelFuture future = ClientConnection.connect(resolved.get(), NetworkingBackend.remote(nativeTransport), connection);
                future.syncUninterruptibly();
                if (session.state() != BotState.CONNECTING) {
                    connection.disconnect(Text.literal("Cancelled"));
                    return;
                }
                String name = session.name();
                UUID uuid = UUID.nameUUIDFromBytes(("OfflinePlayer:" + name).getBytes(StandardCharsets.UTF_8));
                GameProfile profile = new GameProfile(uuid, name);
                ServerInfo info = new ServerInfo(name, ip, ServerInfo.ServerType.OTHER);
                ClientLoginNetworkHandler handler = new ClientLoginNetworkHandler(connection, mc, info, null, false, null,
                        status -> { }, new ClientChunkLoadProgress(), null);
                connection.connect(address.getAddress(), address.getPort(), LoginStates.C2S, LoginStates.S2C, handler, false);
                connection.send(new LoginHelloC2SPacket(profile.name(), profile.id()));
                session.setConnection(connection);
            } catch (Exception error) {
                fail(session, "Ошибка подключения: " + error.getMessage());
            }
        }, "Bot-Connector-" + session.name());
        thread.setDaemon(true);
        thread.start();
    }

    private static void fail(BotSession session, String reason) {
        session.setState(BotState.ERROR);
        session.setError(reason);
        MinecraftClient.getInstance().execute(() -> BotManager.get().onConnectFailed(session));
    }
}
