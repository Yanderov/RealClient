package realclient.module.impl.combat.newreleon;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import realclient.module.impl.combat.newreleon.aura.NEWAngleConnection;
import realclient.module.impl.combat.newreleon.aura.deltacrit.DeltaCritGlobalTickBridge;
import realclient.module.impl.combat.newreleon.event.NEWEvent;
import realclient.module.impl.combat.newreleon.event.bus.NEWEventBus;
import realclient.module.impl.combat.newreleon.event.impl.NEWDrawEvent;
import realclient.module.impl.combat.newreleon.event.impl.NEWTickEvent;

public final class NEWCombatRuntime {
    private static final NEWEventBus EVENT_BUS = new NEWEventBus();
    private static final List<NEWModule> MODULES = new CopyOnWriteArrayList<>();
    private static boolean initialized;

    private NEWCombatRuntime() {
    }

    public static synchronized void ensureInitialized() {
        if (initialized) return;
        initialized = true;
        EVENT_BUS.register(DeltaCritGlobalTickBridge.INSTANCE);
        EVENT_BUS.register(NEWAngleConnection.INSTANCE);
        ClientTickEvents.START_CLIENT_TICK.register(NEWCombatRuntime::onStartTick);
        ClientTickEvents.END_CLIENT_TICK.register(NEWCombatRuntime::onEndTick);
        HudRenderCallback.EVENT.register((context, tickCounter) -> {
            NEWRender2D.begin(context);
            try {
                EVENT_BUS.post(new NEWDrawEvent(context, tickCounter.getTickProgress(false)));
            } finally {
                NEWRender2D.end();
            }
        });
        NEWFriendUtils.load();
    }

    static void registerModule(NEWModule module) {
        if (!MODULES.contains(module)) MODULES.add(module);
    }

    public static NEWEventBus getEventBus() {
        return EVENT_BUS;
    }

    public static <T extends NEWEvent> T postEvent(T event) {
        // Background bot sessions now run their own tick (BotSession.tickWorld swaps the
        // profile in): let their combat events through instead of dropping them.
        return EVENT_BUS.post(event);
    }

    public static void registerListener(Object listener) {
        EVENT_BUS.register(listener);
    }

    private static void onStartTick(MinecraftClient client) {
        EVENT_BUS.post(new NEWTickEvent.NEWPre(client));
    }

    private static void onEndTick(MinecraftClient client) {
        EVENT_BUS.post(new NEWTickEvent.NEWPost(client));
        for (NEWModule module : MODULES) {
            if (module.isEnabled()) module.onTick(client);
        }
    }
}
