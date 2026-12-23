package realclient.utils.invsee;

import java.io.IOException;
import realclient.utils.invsee.InventoryRelayProtocol.Peer;
import realclient.utils.invsee.InventoryRelayProtocol.Server;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.screen.ScreenHandler;

public final class InventoryCaptureSession implements AutoCloseable {

    private long deadline;

    private boolean dirty;

    private byte[] lastFrame;

    private static InventoryCaptureSession active;

    private ScreenHandler captured;

    private boolean closed;

    private final Server server = new Server(var1 -> MinecraftClient.getInstance().execute(() -> this.accept(var1)));

    private long lastSent;

    private Peer peer;

    private ScreenHandler before;

    private long lastCaptured;

    public static void contentReceived(int var0) {
        InventoryCaptureSession inventoryCaptureSession = active;
        if (inventoryCaptureSession != null && inventoryCaptureSession.peer != null) {
            MinecraftClient client = MinecraftClient.getInstance();
            if (inventoryCaptureSession.captured == null || 
                client.player == null || 
                inventoryCaptureSession.captured == client.player.currentScreenHandler) {
                if (client.player != null && 
                    client.player.currentScreenHandler != inventoryCaptureSession.before && 
                    client.player.currentScreenHandler.syncId == var0) {
                    inventoryCaptureSession.captured = client.player.currentScreenHandler;
                    inventoryCaptureSession.dirty = true;
                }
            }
        }
    }

    private void accept(Peer peer) {
        if (!this.closed && peer.isOpen()) {
            MinecraftClient client = MinecraftClient.getInstance();
            if (client.player == null || client.getNetworkHandler() == null) {
                peer.send(InventoryFrame.status(1, "Отправитель не подключён к серверу."));
            } else if (this.peer != null && this.peer.isOpen()) {
                peer.send(InventoryFrame.status(1, "Отправитель уже обслуживает другой запрос."));
            } else {
                this.peer = peer;
                this.before = client.player.currentScreenHandler;
                this.captured = null;
                this.lastFrame = null;
                this.dirty = false;
                this.deadline = System.nanoTime() + 10000000000L;
                this.lastSent = 0L;
                this.lastCaptured = 0L;
                peer.onClose(() -> client.execute(() -> {
                    if (this.peer == peer) {
                        this.peer = null;
                        this.captured = null;
                        this.before = null;
                        this.lastFrame = null;
                    }
                }));
                client.getNetworkHandler().sendChatCommand("invsee " + peer.nickname);
            }
        } else {
            peer.close();
        }
    }

    @Override
    public void close() {
        this.closed = true;
        if (active == this) {
            active = null;
        }
        this.server.close();
        this.peer = null;
        this.captured = null;
        this.before = null;
        this.lastFrame = null;
    }

    public void tick() {
        if (this.peer != null && this.peer.isOpen()) {
            MinecraftClient client = MinecraftClient.getInstance();
            long lastCaptured = System.nanoTime();
            if (client.player == null || client.world == null) {
                this.fail("Отправитель отключился от сервера.");
            } else if (this.captured == null) {
                if (lastCaptured > this.deadline) {
                    this.fail("Сервер не открыл /invsee. Проверьте право на команду у отправителя.");
                }
            } else if (client.currentScreen instanceof HandledScreen abstractContainerScreen && 
                abstractContainerScreen.getScreenHandler() == this.captured && 
                client.player.currentScreenHandler == this.captured) {
                try {
                    if (this.dirty && lastCaptured - this.lastCaptured >= 50000000L || lastCaptured - this.lastCaptured >= 1000000000L) {
                        this.lastFrame = InventoryFrame.capture(abstractContainerScreen);
                        this.dirty = false;
                        this.lastCaptured = lastCaptured;
                    }
                    if (this.lastFrame != null && (this.lastSent == 0L || lastCaptured - this.lastSent >= 100000000L)) {
                        this.peer.send(this.lastFrame);
                        this.lastSent = lastCaptured;
                    }
                } catch (Exception failure) {
                    this.fail("Не удалось передать инвентарь: " + failure.getMessage());
                }
            } else {
                this.peer.send(InventoryFrame.status(2, "Отправитель закрыл инвентарь."));
                this.peer = null;
                this.captured = null;
            }
        }
    }

    public static void slotReceived(int var0) {
        InventoryCaptureSession inventoryCaptureSession = active;
        if (inventoryCaptureSession != null && 
            inventoryCaptureSession.captured != null && 
            inventoryCaptureSession.captured.syncId == var0) {
            inventoryCaptureSession.dirty = true;
        }
    }

    public InventoryCaptureSession() throws IOException {
        active = this;
    }

    private void fail(String var1) {
        if (this.peer != null) {
            this.peer.send(InventoryFrame.status(1, var1));
        }
        this.peer = null;
        this.captured = null;
        this.before = null;
        this.lastFrame = null;
    }
}
