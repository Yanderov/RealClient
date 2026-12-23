package realclient.wonderful.runtime;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.network.packet.Packet;
import realclient.event.EventManager;
import realclient.event.impl.EventPacket;
import realclient.wonderful.combat.WonderfulTpsCalculator;
import realclient.wonderful.module.WonderfulTpsSync;
import realclient.wonderful.conflict.WonderfulConflictCoordinator;

public final class WonderfulRuntime {
    private static final WonderfulRuntime INSTANCE = new WonderfulRuntime();

    private final MinecraftClient client = MinecraftClient.getInstance();
    private final WonderfulDispatcher dispatcher = new WonderfulDispatcher(this);
    private final WonderfulTpsCalculator tpsCalculator = new WonderfulTpsCalculator();
    private ClientPlayerEntity observedPlayer;
    private ClientWorld observedWorld;
    private WonderfulTpsSync tpsSync;
    private boolean bootstrapped;

    private WonderfulRuntime() {
    }

    public static WonderfulRuntime getInstance() {
        return INSTANCE;
    }

    public static void bootstrap() {
        WonderfulRuntime runtime = getInstance();
        if (runtime.bootstrapped) {
            return;
        }
        EventManager.register(runtime.dispatcher);
        runtime.bootstrapped = true;
    }

    public void attachTpsSync(WonderfulTpsSync tpsSync) { this.tpsSync = tpsSync; }
    public WonderfulTpsCalculator getTpsCalculator() { return tpsCalculator; }
    public WonderfulTpsSync getTpsSync() { return tpsSync; }

    public void onPlayerTickHead() {
        refreshLifecycle();
        enforceConflictsNow();
    }

    public void enforceConflictsNow() {
        // Jump-delay removal now lives in DeltaNoDelay ("Прыжки"); nothing to claim here.
    }

    public void onPacket(EventPacket event) {
        Packet<?> packet = event.getPacket();
        if (packet == null) {
            return;
        }
        refreshLifecycle();
        tpsCalculator.onPacket(event);
    }

    public void onWorldChanged() {
        resetLifecycle();
    }

    public void resetLifecycle() {
        tpsCalculator.reset();
        observedPlayer = null;
        observedWorld = null;

    }

    private void refreshLifecycle() {
        ClientPlayerEntity player = client.player;
        ClientWorld world = client.world;
        if (player == null || world == null) {
            if (observedPlayer != null || observedWorld != null) {
                resetLifecycle();
            }
            return;
        }
        if (player != observedPlayer || world != observedWorld) {
            resetLifecycle();
            observedPlayer = player;
            observedWorld = world;
        }
    }
}
