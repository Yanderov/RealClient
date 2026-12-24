package realclient.module.impl.combat.aura;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import realclient.module.impl.combat.aura.AngleConnection;
import realclient.module.impl.combat.aura.crit.CritGlobalTickBridge;
import realclient.module.impl.combat.aura.event.AuraEvent;
import realclient.module.impl.combat.aura.event.bus.EventBus;
import realclient.module.impl.combat.aura.event.impl.DrawEvent;
import realclient.module.impl.combat.aura.event.impl.TickEvent;

public final class CombatRuntime {
    private static final EventBus EVENT_BUS = new EventBus();
    private static final List<AuraModule> MODULES = new CopyOnWriteArrayList<>();
    private static boolean initialized;

    private CombatRuntime() {
    }

    public static synchronized void ensureInitialized() {
        if (initialized) return;
        initialized = true;
        EVENT_BUS.register(CritGlobalTickBridge.INSTANCE);
        EVENT_BUS.register(AngleConnection.INSTANCE);
        ClientTickEvents.START_CLIENT_TICK.register(CombatRuntime::onStartTick);
        ClientTickEvents.END_CLIENT_TICK.register(CombatRuntime::onEndTick);
        HudRenderCallback.EVENT.register((context, tickCounter) -> {
            Render2D.begin(context);
            try {
                EVENT_BUS.post(new DrawEvent(context, tickCounter.getTickProgress(false)));
            } finally {
                Render2D.end();
            }
        });
        FriendUtils.load();
    }

    static void registerModule(AuraModule module) {
        if (!MODULES.contains(module)) MODULES.add(module);
    }

    public static EventBus getEventBus() {
        return EVENT_BUS;
    }

    public static <T extends AuraEvent> T postEvent(T event) {
        // Background bot sessions now run their own tick (BotSession.tickWorld swaps the
        // profile in): let their combat events through instead of dropping them.
        return EVENT_BUS.post(event);
    }

    public static void registerListener(Object listener) {
        EVENT_BUS.register(listener);
    }

    private static void onStartTick(MinecraftClient client) {
        EVENT_BUS.post(new TickEvent.NEWPre(client));
    }

    private static void onEndTick(MinecraftClient client) {
        EVENT_BUS.post(new TickEvent.NEWPost(client));
        for (AuraModule module : MODULES) {
            if (module.isEnabled()) module.onTick(client);
        }
    }
}
