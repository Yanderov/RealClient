package vesence.utils.combat;

import net.minecraft.client.MinecraftClient;

public final class ServerActionCoordinator {
    public static final String ELYTRA_SWAP = "ElytraSwap";
    public static final String AUTO_TOTEM = "AutoTotem";
    public static final String AUTO_SWAP = "AutoSwap";
    public static final String AUTO_TOOL = "AutoTool";
    public static final String INVENTORY_SORT = "InventorySort";
    public static final String MAX_DAMAGE = "MaxDamage";
    public static final String KEY_FINDER = "KeyFinder";

    private static final MinecraftClient mc = MinecraftClient.getInstance();
    private static final ServerActionLockState STATE = new ServerActionLockState();
    private static Object trackedPlayer;
    private static Object trackedWorld;

    private ServerActionCoordinator() {
    }

    public static synchronized boolean tryAcquire(String owner, int leaseTicks) {
        if (!ensureContext()) return false;
        return STATE.tryAcquire(owner, mc.player.age, leaseTicks);
    }

    public static synchronized boolean refresh(String owner, int leaseTicks) {
        if (!ensureContext()) return false;
        return STATE.refresh(owner, mc.player.age, leaseTicks);
    }

    public static synchronized boolean emergencyAcquire(String owner, int leaseTicks) {
        if (!ensureContext()) return false;
        STATE.forceAcquire(owner, mc.player.age, leaseTicks);
        return true;
    }

    public static synchronized void release(String owner, int postHoldTicks) {
        if (!ensureContext()) {
            STATE.reset();
            return;
        }
        STATE.release(owner, mc.player.age, postHoldTicks);
    }

    public static synchronized boolean isCombatBlocked() {
        return ensureContext() && STATE.isBlocked(mc.player.age);
    }

    public static synchronized boolean isOwnedBy(String owner) {
        return ensureContext() && STATE.isOwnedBy(owner, mc.player.age);
    }

    public static synchronized String owner() {
        return ensureContext() ? STATE.owner(mc.player.age) : null;
    }

    public static synchronized void reset() {
        STATE.reset();
        trackedPlayer = mc.player;
        trackedWorld = mc.world;
    }

    private static boolean ensureContext() {
        if (mc.player == null || mc.world == null) {
            STATE.reset();
            trackedPlayer = null;
            trackedWorld = null;
            return false;
        }
        if (trackedPlayer != mc.player || trackedWorld != mc.world) {
            STATE.reset();
            trackedPlayer = mc.player;
            trackedWorld = mc.world;
        }
        return true;
    }
}
