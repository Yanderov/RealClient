package realclient.module.impl.misc;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.boss.BossBar;
import net.minecraft.network.packet.s2c.play.GameMessageS2CPacket;
import realclient.event.EventInit;
import realclient.event.impl.EventChangeWorld;
import realclient.event.impl.EventPacket;
import realclient.event.impl.EventUpdate;
import realclient.mixin.BossBarHudAccessor;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.utils.friends.FriendStorage;

import java.util.Locale;

/**
 * Skycore AutoAccept port: accepts teleport requests from chat, but never while a
 * PvP boss bar ("pvp"/"пвп") is up (or was up within the last 250 ms). The accept
 * itself is scheduled to the next tick and re-validates world, connection, the
 * acceptAll snapshot and the PvP gate before sending "tpaccept" / "tpaccept all".
 */
@IModule(name = "AutoAccept", description = "Принимает запросы на телепортацию", category = Category.MISC, bind = -1)
@Environment(EnvType.CLIENT)
public class AutoAccept extends Module {

    private static final String[] TELEPORT_REQUESTS = {
            "телепортироваться",
            "просит к вам телепортироваться",
            "запрашивает телепорт к вам",
            "хочет к вам телепортироваться",
            "приглашает вас к себе",
            "has requested teleport",
            "has requested to teleport to you"
    };

    /** Grace window after the PvP boss bar disappears, in nanoseconds (250 ms). */
    private static final long PVP_GRACE_NANOS = 250_000_000L;

    private static AutoAccept instance;

    private final BooleanSetting acceptAll = new BooleanSetting("Принимать всех", false);
    private final BooleanSetting onlyFriends = new BooleanSetting("Только от друзей", true)
            .hidden(() -> acceptAll.get());

    private long lastPvp;
    private ClientWorld lastLevel;
    private Runnable pendingAccept;

    public AutoAccept() {
        instance = this;
        addSettings(onlyFriends, acceptAll);
    }

    public static AutoAccept getInstance() {
        return instance;
    }

    @Override
    public void onDisable() {
        cancelPendingAction();
        super.onDisable();
    }

    @EventInit
    public void onWorldChange(EventChangeWorld event) {
        cancelPendingAction();
    }

    @EventInit
    public void onTick(EventUpdate event) {
        updatePvp();
        if (pendingAccept != null) {
            Runnable pending = pendingAccept;
            pendingAccept = null;
            pending.run();
        }
    }

    @EventInit
    public void onPacket(EventPacket event) {
        if (event.isSend()) return;
        if (!(event.getPacket() instanceof GameMessageS2CPacket packet)) return;
        // While PvP is active teleport requests are ignored entirely.
        if (updatePvp()) return;

        String message = packet.content().getString().toLowerCase(Locale.ROOT);
        if (!isTeleportRequest(message)) return;

        if (acceptAll.get()) {
            scheduleAccept();
            return;
        }
        if (onlyFriends.get() && !isFriendRequest(message)) return;
        scheduleAccept();
    }

    private void scheduleAccept() {
        if (pendingAccept != null) return;
        ClientPlayNetworkHandler connection = mc.getNetworkHandler();
        if (connection == null) return;
        ClientWorld level = mc.world;
        boolean snapshotAcceptAll = acceptAll.get();
        pendingAccept = () -> runScheduledAccept(level, connection, snapshotAcceptAll);
    }

    private void runScheduledAccept(ClientWorld level, ClientPlayNetworkHandler connection, boolean snapshotAcceptAll) {
        pendingAccept = null;
        if (!enable) return;
        if (mc.player == null) return;
        if (mc.world != level) return;
        if (connection == null) return;
        if (mc.getNetworkHandler() != connection) return;
        if (updatePvp()) return;
        if (acceptAll.get() != snapshotAcceptAll) return;
        connection.sendChatCommand(snapshotAcceptAll ? "tpaccept all" : "tpaccept");
    }

    public void cancelPendingAction() {
        pendingAccept = null;
    }

    /** True while a PvP boss bar is shown, or was shown less than 250 ms ago. */
    private boolean updatePvp() {
        if (lastLevel != mc.world) {
            lastLevel = mc.world;
            lastPvp = 0L;
        }
        if (mc.world == null || mc.player == null) return false;

        long now = System.nanoTime();
        boolean pvpNow = false;
        try {
            BossBarHudAccessor bars = (BossBarHudAccessor) (Object) mc.inGameHud.getBossBarHud();
            if (bars != null && bars.getBossBars() != null) {
                for (BossBar bar : bars.getBossBars().values()) {
                    if (bar == null || bar.getName() == null) continue;
                    String name = bar.getName().getString().toLowerCase(Locale.ROOT);
                    if (name.contains("pvp") || name.contains("пвп")) {
                        pvpNow = true;
                        break;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        if (pvpNow) lastPvp = now;
        return pvpNow || (lastPvp != 0L && now - lastPvp < PVP_GRACE_NANOS);
    }

    static boolean isTeleportRequest(String message) {
        for (String keyword : TELEPORT_REQUESTS) {
            if (message.contains(keyword)) return true;
        }
        return false;
    }

    private static boolean isFriendRequest(String message) {
        for (String friend : FriendStorage.getFriends()) {
            if (friend == null || friend.isEmpty()) continue;
            if (message.contains(friend.toLowerCase(Locale.ROOT))) return true;
        }
        return false;
    }
}
