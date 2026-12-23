package realclient.utils.invsee;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.net.ConnectException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.Set;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

public final class InventoryRelayProtocol {

    private static final String MAGIC = "REALCLIENT_INVSEE_1";

    public static final int MAX_FRAME = 16777216;

    public static final int PORT = 38196;

    private static String token() throws IOException {
        Path path = Path.of(System.getProperty("user.home"), ".silentrot");
        Files.createDirectories(path);
        String var10;
        try (FileChannel fileChannel = FileChannel.open(path.resolve("invsee-bridge.key"), StandardOpenOption.CREATE, StandardOpenOption.READ, StandardOpenOption.WRITE);
            FileLock fileLock = fileChannel.lock()) {
            if (fileChannel.size() != 64L) {
                byte[] bytes = new byte[32];
                new SecureRandom().nextBytes(bytes);
                byte[] bytes2 = HexFormat.of().formatHex(bytes).getBytes(StandardCharsets.US_ASCII);
                fileChannel.truncate(0L);
                fileChannel.position(0L);
                fileChannel.write(ByteBuffer.wrap(bytes2));
                fileChannel.force(true);
            }
            ByteBuffer buffer = ByteBuffer.allocate(64);
            fileChannel.position(0L);
            while (buffer.hasRemaining()) {
                if (fileChannel.read(buffer) < 0) {
                    throw new EOFException("IPC key is incomplete");
                }
            }
            var10 = new String(buffer.array(), StandardCharsets.US_ASCII);
        }
        return var10;
    }

    public static boolean validName(String var0) {
        return var0 != null && var0.matches("[A-Za-z0-9_]{1,16}");
    }

    private InventoryRelayProtocol() {
    }

    public static final class Client implements AutoCloseable {

        private volatile Socket socket;

        private volatile boolean closed;

        public Client(String var1, Consumer<byte[]> consumer, Consumer<String> consumer2) {
            if (!InventoryRelayProtocol.validName(var1)) {
                throw new IllegalArgumentException("Некорректный ник игрока");
            } else {
                Thread.startVirtualThread(() -> {
                    try {
                        String var4 = InventoryRelayProtocol.token();
                        Socket socket = new Socket();
                        this.socket = socket;
                        if (!this.closed) {
                            socket.connect(new InetSocketAddress("127.0.0.1", 38196), 1500);
                            socket.setTcpNoDelay(true);
                            socket.setSoTimeout(12000);
                            DataOutputStream dataOutputStream = new DataOutputStream(socket.getOutputStream());
                            dataOutputStream.writeUTF("REALCLIENT_INVSEE_1");
                            dataOutputStream.writeUTF(var4);
                            dataOutputStream.writeUTF(var1);
                            dataOutputStream.flush();
                            DataInputStream dataInputStream = new DataInputStream(socket.getInputStream());
                            while (!this.closed) {
                                int var8 = dataInputStream.readInt();
                                if (var8 < 1 || var8 > 16777216) {
                                    throw new IOException("Invalid inventory frame size");
                                }
                                byte[] nBytes = dataInputStream.readNBytes(var8);
                                if (nBytes.length != var8) {
                                    throw new EOFException();
                                }
                                consumer.accept(nBytes);
                            }
                            return;
                        }
                        socket.close();
                    } catch (RuntimeException | IOException failure) {
                        if (!this.closed) {
                            consumer2.accept(failure instanceof ConnectException ? "Отправитель не найден. Включите режим «Отправитель» во втором Minecraft или установите мод-мост." : (failure instanceof SocketTimeoutException ? "Отправитель не ответил вовремя. Проверьте доступ к /invsee." : "Связь с отправителем потеряна."));
                        }
                        return;
                    } finally {
                        this.close();
                    }
                });
            }
        }

        @Override
        public void close() {
            this.closed = true;
            Socket socket = this.socket;
            if (socket != null) {
                try {
                    socket.close();
                } catch (IOException failure) {
                }
            }
        }
    }

    public static final class Peer implements AutoCloseable {

        private volatile boolean closed;

        private final ArrayBlockingQueue<byte[]> outgoing = new ArrayBlockingQueue<>(2);

        private volatile Runnable onClose = () -> {
        };

        public final String nickname;

        private final Socket socket;

        private void start() {
            Thread.startVirtualThread(() -> {
                try {
                    DataOutputStream dataOutputStream = new DataOutputStream(this.socket.getOutputStream());
                    while (!this.closed) {
                        byte[] bytes = this.outgoing.poll(1L, TimeUnit.SECONDS);
                        if (bytes != null) {
                            dataOutputStream.writeInt(bytes.length);
                            dataOutputStream.write(bytes);
                            dataOutputStream.flush();
                        }
                    }
                } catch (InterruptedException | IOException failure) {
                    this.close();
                }
            });
            Thread.startVirtualThread(() -> {
                while (true) {
                    try {
                        if (this.socket.getInputStream().read() >= 0) {
                            continue;
                        }
                    } catch (IOException failure2) {
                    } finally {
                        this.close();
                    }
                    return;
                }
            });
        }

        private Peer(Socket socket, String nickname) {
            this.socket = socket;
            this.nickname = nickname;
        }

        @Override
        public void close() {
            synchronized (this) {
                if (this.closed) {
                    return;
                }
                this.closed = true;
            }
            try {
                this.socket.close();
            } catch (IOException failure) {
            }
            this.onClose.run();
        }

        public boolean isOpen() {
            return !this.closed;
        }

        public void send(byte[] bytes) {
            if (bytes.length > 16777216) {
                throw new IllegalArgumentException("Inventory is too large");
            } else {
                if (!this.closed && !this.outgoing.offer(bytes)) {
                    this.outgoing.poll();
                    this.outgoing.offer(bytes);
                }
            }
        }

        public void onClose(Runnable runnable) {
            synchronized (this) {
                if (!this.closed) {
                    Runnable runnable2 = this.onClose;
                    this.onClose = () -> {
                        runnable2.run();
                        runnable.run();
                    };
                    return;
                }
            }
            runnable.run();
        }
    }

    public static final class Server implements AutoCloseable {

        private final ServerSocket listener;

        private final Set<Peer> peers = ConcurrentHashMap.newKeySet();

        private volatile boolean closed;

        public Server(Consumer<Peer> consumer) throws IOException {
            String var2 = InventoryRelayProtocol.token();
            this.listener = new ServerSocket();
            this.listener.bind(new InetSocketAddress(InetAddress.getByName("127.0.0.1"), 38196), 4);
            Thread.startVirtualThread(() -> {
                while (!this.closed) {
                    try {
                        Socket socket = this.listener.accept();
                        Thread.startVirtualThread(() -> this.authenticate(socket, var2, consumer));
                    } catch (IOException failure) {
                        if (!this.listener.isClosed()) {
                            this.close();
                        }
                    }
                }
            });
        }

        @Override
        public void close() {
            this.closed = true;
            try {
                this.listener.close();
            } catch (IOException failure) {
            }
            this.peers.forEach(Peer::close);
            this.peers.clear();
        }

        private void authenticate(Socket socket, String var2, Consumer<Peer> consumer) {
            try {
                socket.setSoTimeout(3000);
                socket.setTcpNoDelay(true);
                DataInputStream dataInputStream = new DataInputStream(socket.getInputStream());
                if (!"REALCLIENT_INVSEE_1".equals(dataInputStream.readUTF()) || 
                    !MessageDigest.isEqual(var2.getBytes(StandardCharsets.US_ASCII), dataInputStream.readUTF()
                    .getBytes(StandardCharsets.US_ASCII))) {
                    throw new IOException("Invalid IPC authentication");
                }
                String uTF = dataInputStream.readUTF();
                if (!InventoryRelayProtocol.validName(uTF)) {
                    throw new IOException("Invalid player name");
                }
                socket.setSoTimeout(0);
                Peer peer = new Peer(socket, uTF);
                this.peers.add(peer);
                peer.onClose(() -> this.peers.remove(peer));
                if (this.closed) {
                    peer.close();
                    return;
                }
                peer.start();
                consumer.accept(peer);
            } catch (RuntimeException | IOException failure) {
                try {
                    socket.close();
                } catch (IOException failure2) {
                }
            }
        }
    }
}
